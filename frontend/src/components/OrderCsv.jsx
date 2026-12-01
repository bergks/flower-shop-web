import { useReducer, useState } from 'react';
import { exportOrders, importOrders } from '../api/orders.js';
import { useSubmission } from '../hooks/useSubmission.js';
import { formatDate } from '../utils/format.js';
import {
  canApplyImport, changeImport, csvFilename, csvRowError, downloadCsv, exportOrderParams, importModes, initialImport, maxCsvBytes,
} from '../utils/orderCsv.js';
import { Feedback } from './Feedback.jsx';
import { FormField } from './FormField.jsx';
import { StatusBadge } from './OrderBadges.jsx';
import { Modal, Pagination } from './WorkControls.jsx';

const rowActions = {
  CREATE: { preview: 'Создать', apply: 'Создан', className: 'badge' },
  UPDATE: { preview: 'Обновить', apply: 'Обновлён', className: 'badge badge--neutral' },
  ERROR: { preview: 'Ошибка', apply: 'Ошибка', className: 'badge order-status--cancelled' },
};

const rowFields = {
  orderNumber: 'Номер заказа', customerId: 'Клиент', bouquetId: 'Букет', quantity: 'Количество',
  orderDate: 'Дата заказа', deliveryDate: 'Дата доставки', status: 'Статус', paid: 'Оплата',
  description: 'Описание', version: 'Версия',
};

export function OrderCsvResults({ result: { total, created, updated, failed, rows }, phase }) {
  const [page, setPage] = useState(0);
  const applied = phase === 'apply';
  const pageSize = 25;
  const columns = {
    'Всего записей': total, [applied ? 'Создано' : 'Будет создано']: created,
    [applied ? 'Обновлено' : 'Будет обновлено']: updated, 'С ошибками': failed,
  };
  return <section className="work-stack" aria-label={applied ? 'Результаты импорта' : 'Результаты проверки'}>
    <h3>{applied ? 'Результаты импорта' : 'Результаты проверки'}</h3>
    <dl className="work-data csv-totals" role="status">{Object.entries(columns).map(([label, count]) => (
      <div key={label}><dt>{label}</dt><dd>{count}</dd></div>
    ))}</dl>
    {failed > 0 && <p>{applied
      ? created + updated > 0 ? 'Импорт выполнен частично.' : 'Изменения не внесены. Проверьте ошибки в таблице.'
      : created + updated > 0 ? 'При импорте будут обработаны корректные записи.' : 'В файле нет корректных записей.'}
    </p>}
    {rows.length > 0 && <div className="table-scroll card" tabIndex={0} role="region" aria-label="Строки CSV">
      <table className="table csv-table">
        <thead><tr><th scope="col">Строка</th><th scope="col">Действие</th><th scope="col">Заказ</th>
          <th scope="col">Данные заказа</th><th scope="col">Ошибки</th></tr></thead>
        <tbody>{rows.slice(page * pageSize, (page + 1) * pageSize).map(({ row, action, id, orderNumber, data, errors }) => (
          <tr key={row}>
            <td>{row}</td><td><span className={rowActions[action].className}>{rowActions[action][phase]}</span></td>
            <td className="work-text">{action === 'CREATE' && !applied ? 'Присвоит сервер'
              : <span title={id ?? undefined}>{orderNumber ?? '—'}</span>}</td>
            <td>{data ? <>
              {data.quantity != null && <span>{data.quantity} шт. · </span>}
              <span className="keep-line">{formatDate(data.orderDate)}</span>
              {data.status && <div className="table-secondary"><StatusBadge status={data.status} /></div>}
              {data.deliveryDate && <small className="table-secondary keep-line">Доставка {formatDate(data.deliveryDate)}</small>}
              {data.paid != null && <small className="table-secondary">{data.paid ? 'Оплачен' : 'Не оплачен'}</small>}
              {data.customerId && <small className="table-secondary work-text">Клиент {data.customerId}</small>}
              {data.bouquetId && <small className="table-secondary work-text">Букет {data.bouquetId}</small>}
            </> : '—'}</td>
            <td>{errors.length ? <ul className="csv-errors">{errors.map((error, index) => (
              <li key={index}>{error.field && <strong>{rowFields[error.field] ?? error.field}. </strong>}{csvRowError(error)}</li>
            ))}</ul> : '—'}</td>
          </tr>
        ))}</tbody>
      </table>
    </div>}
    {rows.length > pageSize && <Pagination page={page} totalPages={Math.ceil(total / pageSize)}
      totalElements={total} onPage={setPage} records="строк" />}
  </section>;
}

function OrderImportDialog({ onClose, onDone }) {
  const [state, dispatch] = useReducer(changeImport, initialImport);
  const [pendingPhase, setPendingPhase] = useState(null);
  const { pending, error, submit, clearError } = useSubmission();
  const { file, mode, preview, applied } = state;
  const fileError = file && (file.size === 0 ? 'Файл пуст.' : file.size > maxCsvBytes ? 'Файл превышает 5 МиБ.' : null);

  function change(type, value) {
    clearError();
    setPendingPhase(null);
    dispatch({ type, value });
  }

  function run(phase) {
    if (pending || !file || fileError || (phase === 'apply' && !canApplyImport(state))) return;
    setPendingPhase(phase);
    if (phase === 'preview') dispatch({ type: 'preview', value: null });
    void submit(() => importOrders(phase, file, mode), (value) => {
      dispatch({ type: phase, value });
      if (phase === 'apply') onDone();
    });
  }

  return <Modal title="Импорт заказов из CSV" onClose={onClose} pending={pending} wide>
    <div className="work-stack" aria-busy={pending}>
      <p>Файл UTF-8 с разделителем «;», первая запись содержит заголовки. До 5 МиБ и 1000 записей.</p>
      <p>Обязательные столбцы <code>customerId</code>, <code>bouquetId</code>, <code>quantity</code> и <code>orderDate</code>.
        Укажите UUID из справочников и даты в формате ГГГГ-ММ-ДД. Пример формата можно получить экспортом заказов.</p>
      <Feedback error={error} />
      {error && pendingPhase === 'apply' && <p>Перед повторной попыткой проверьте список заказов и заново проверьте файл.</p>}
      <fieldset className="form-fields" disabled={pending}>
        <FormField label="Файл CSV" type="file" accept=".csv,text/csv" error={fileError}
          onChange={(event) => change('file', event.target.files[0] ?? null)} />
        <FormField label="Режим импорта" as="select" value={mode} onChange={(event) => change('mode', event.target.value)}>
          {Object.entries(importModes).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
        </FormField>
      </fieldset>
      <p>{mode === 'CREATE_ONLY'
        ? 'Строки с существующим номером будут отклонены.'
        : 'Для обновления укажите существующий orderNumber и актуальную version из экспорта.'}
        {' '}Для пустых и неизвестных номеров сервер создаёт новые заказы.</p>
      <p className="muted">Повторный импорт строк с пустым или неизвестным номером может создать дубликаты.</p>
      {applied ? <OrderCsvResults key="apply" result={applied} phase="apply" />
        : preview && <OrderCsvResults key="preview" result={preview} phase="preview" />}
      {preview && !applied && <p className="muted">При импорте сервер заново проверит данные. Итог может отличаться от предварительной проверки.</p>}
      <div className="work-actions">
        {!applied && <button className="button button--secondary" type="button" disabled={!file || Boolean(fileError) || pending}
          onClick={() => run('preview')}>{pending && pendingPhase === 'preview' ? 'Проверка…' : 'Проверить файл'}</button>}
        {!applied && preview && <button className="button button--primary" type="button"
          disabled={pending || !canApplyImport(state) || Boolean(error && pendingPhase === 'apply')} onClick={() => run('apply')}>
          {pending && pendingPhase === 'apply' ? 'Импорт…' : 'Подтвердить импорт'}
        </button>}
        <button className="button button--quiet" type="button" disabled={pending} onClick={onClose}>Закрыть</button>
      </div>
    </div>
  </Modal>;
}

export function OrderCsv({ query, manage, onImported }) {
  const [importOpen, setImportOpen] = useState(false);
  const { pending, error, submit } = useSubmission();
  return <>
    <div className="work-actions">
      <button className="button button--secondary" type="button" disabled={pending} onClick={() => {
        void submit(() => exportOrders(exportOrderParams(query)), ({ data, disposition }) => downloadCsv(data, csvFilename(disposition)));
      }}>{pending ? 'Экспорт…' : 'Экспорт CSV'}</button>
      {manage && <button className="button button--secondary" type="button" onClick={() => setImportOpen(true)}>Импорт CSV</button>}
    </div>
    <Feedback error={error} />
    {manage && importOpen && <OrderImportDialog onClose={() => setImportOpen(false)} onDone={onImported} />}
  </>;
}
