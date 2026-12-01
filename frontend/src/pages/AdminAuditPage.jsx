import { useState } from 'react';
import { listAudit } from '../api/admin.js';
import { AdminFilterActions, AdminListOptions } from '../components/AdminFilters.jsx';
import { Feedback } from '../components/Feedback.jsx';
import { FormField } from '../components/FormField.jsx';
import { LoadState, Modal, Pagination } from '../components/WorkControls.jsx';
import { useAdminList } from '../hooks/useAdminList.js';
import { auditFilterParams, auditQuery, auditSort, toLocalDateInput } from '../utils/adminQuery.js';
import { formatDateTime } from '../utils/format.js';

const eventNames = {
  ACTIVATE: 'Активация', ADD_TAG: 'Добавление тега', ARCHIVE: 'Архивирование', CHANGE_ROLES: 'Изменение ролей',
  CHANGE_STATUS: 'Изменение статуса', CREATE: 'Создание', DEACTIVATE: 'Деактивация', DELETE: 'Удаление',
  LOGIN_FAILED: 'Неудачный вход', LOGIN_LOCKED: 'Блокировка входа', LOGIN_SUCCEEDED: 'Успешный вход', LOGOUT: 'Выход',
  PASSWORD_CHANGED: 'Смена пароля', PASSWORD_CHANGE_FAILED: 'Неудачная смена пароля',
  PERMANENT_DELETE: 'Окончательное удаление', REFRESH_FAILED: 'Неудачное обновление сессии',
  REMOVE_TAG: 'Удаление тега', RESET_PASSWORD: 'Сброс пароля', RESTORE: 'Восстановление',
  TOKEN_REFRESHED: 'Обновление сессии', UPDATE: 'Изменение',
};
const entityNames = {
  BOUQUET: 'Букет', CUSTOMER: 'Клиент', ORDER: 'Заказ', ORDER_NOTE: 'Заметка заказа', USER_ACCOUNT: 'Учётная запись',
};
const compactId = (id) => !id ? '—' : id.length > 16 ? `${id.slice(0, 8)}…${id.slice(-4)}` : id;

function AuditFilters({ query, apply, reset, remoteError }) {
  const [validation, setValidation] = useState(null);
  const errors = validation?.fieldErrors ?? remoteError?.fieldErrors;
  return <form className="card work-panel work-stack" aria-label="Фильтры аудита"
    onChange={() => setValidation(null)} onSubmit={(event) => {
      event.preventDefault();
      const { params, error } = auditFilterParams(new FormData(event.currentTarget));
      setValidation(error);
      if (!error) apply(params);
    }}>
    <Feedback error={validation} />
    <div className="work-grid">
      <FormField label="Поиск по описанию" name="search" type="search" defaultValue={query.search} error={errors?.search} />
      <FormField label="UUID пользователя" name="userId" defaultValue={query.userId} error={errors?.userId} />
      <FormField label="Тип события" name="eventType" list="audit-events" defaultValue={query.eventType}
        maxLength={50} error={errors?.eventType} />
      <datalist id="audit-events">{Object.entries(eventNames).map(([code, name]) => <option key={code} value={code} label={name} />)}</datalist>
      <FormField label="Тип сущности" name="entityType" list="audit-entities" defaultValue={query.entityType}
        maxLength={50} error={errors?.entityType} />
      <datalist id="audit-entities">{Object.entries(entityNames).map(([code, name]) => <option key={code} value={code} label={name} />)}</datalist>
      <FormField label="UUID сущности" name="entityId" defaultValue={query.entityId} error={errors?.entityId} />
      <FormField label="Идентификатор запроса (Correlation ID)" name="correlationId" defaultValue={query.correlationId}
        maxLength={100} error={errors?.correlationId} />
      <FormField label="Дата и время с" name="dateFrom" type="datetime-local" step="1"
        defaultValue={toLocalDateInput(query.dateFrom)} error={errors?.dateFrom} />
      <FormField label="Дата и время по" name="dateTo" type="datetime-local" step="1"
        defaultValue={toLocalDateInput(query.dateTo)} error={errors?.dateTo} />
      <AdminListOptions query={query} sorts={auditSort} />
    </div>
    <p className="field__hint">Дата и время указываются в часовом поясе браузера.</p>
    <AdminFilterActions onReset={reset} />
  </form>;
}

function AuditUser({ event }) {
  if (!event.userId && !event.userFullName && !event.userEmail) return '—';
  return <>
    {event.userFullName ?? event.userEmail ?? compactId(event.userId)}
    {event.userEmail && event.userFullName && <small className="table-secondary">{event.userEmail}</small>}
  </>;
}

function AuditTable({ events, open }) {
  return <div className="table-scroll card" tabIndex={0} role="region" aria-label="Таблица событий аудита">
    <table className="table admin-table audit-table">
      <thead><tr>
        <th scope="col">Дата и время</th><th scope="col">Пользователь</th><th scope="col">Тип события</th>
        <th scope="col">Сущность</th><th scope="col">UUID сущности</th><th scope="col">Описание</th>
        <th scope="col">Correlation ID</th><th scope="col">Подробности</th>
      </tr></thead>
      <tbody>{events.map((event) => <tr key={event.id}>
        <td className="keep-line">{formatDateTime(event.createdAt)}</td>
        <td className="work-text"><AuditUser event={event} /></td>
        <td title={event.eventType}>{eventNames[event.eventType] ?? event.eventType ?? '—'}</td>
        <td title={event.entityType ?? undefined}>{entityNames[event.entityType] ?? event.entityType ?? '—'}</td>
        <td><code title={event.entityId ?? undefined}>{compactId(event.entityId)}</code></td>
        <td><span className="audit-description">{event.description ?? '—'}</span></td>
        <td><code title={event.correlationId ?? undefined}>{compactId(event.correlationId)}</code></td>
        <td><button className="text-button" type="button" onClick={() => open(event)}>Открыть</button></td>
      </tr>)}</tbody>
    </table>
  </div>;
}

function AuditDetails({ event, onClose }) {
  const [message, setMessage] = useState(null);
  const [error, setError] = useState(null);
  const ids = [
    ['UUID пользователя', event.userId], ['UUID сущности', event.entityId], ['Correlation ID', event.correlationId],
  ];

  async function copy(label, value) {
    setMessage(null);
    setError(null);
    try {
      await navigator.clipboard.writeText(value);
      setMessage(`${label} скопирован.`);
    } catch {
      setError({ message: 'Не удалось скопировать значение. Выделите его и скопируйте вручную.' });
    }
  }

  return <Modal title="Событие аудита" onClose={onClose}>
    <div className="work-stack">
      <dl className="work-data">
        <dt>Дата и время</dt><dd>{formatDateTime(event.createdAt)}</dd>
        <dt>Пользователь</dt><dd><AuditUser event={event} /></dd>
        <dt>Тип события</dt><dd>{eventNames[event.eventType] ?? event.eventType ?? '—'} <code>{event.eventType}</code></dd>
        <dt>Сущность</dt><dd>{entityNames[event.entityType] ?? event.entityType ?? '—'} <code>{event.entityType}</code></dd>
        <dt>Описание</dt><dd className="work-text">{event.description ?? '—'}</dd>
        {ids.map(([label, value]) => <div key={label}>
          <dt>{label}</dt><dd className="work-actions">
            <code>{value ?? '—'}</code>
            {value && <button className="text-button" type="button" aria-label={`Скопировать ${label}`}
              onClick={() => { void copy(label, value); }}>Скопировать</button>}
          </dd>
        </div>)}
      </dl>
      <Feedback error={error} message={message} />
      <div className="work-actions"><button className="button button--secondary" type="button" onClick={onClose}>Закрыть</button></div>
    </div>
  </Modal>;
}

export function AdminAuditPage() {
  const { query, resource, result, filterKey, setFilters, changePage } = useAdminList(auditQuery, listAudit);
  const [selected, setSelected] = useState(null);
  const [formKey, setFormKey] = useState(0);
  return <div className="work-stack">
    <header className="work-header"><h1>Журнал аудита</h1></header>
    <AuditFilters key={`${filterKey}-${formKey}`} query={query} remoteError={resource.error} apply={setFilters}
      reset={() => { setFilters({}); setFormKey((key) => key + 1); }} />
    <LoadState resource={resource} />
    {result && <>
      {result.content.length ? <AuditTable events={result.content} open={setSelected} />
        : <p className="empty-state card">События не найдены.</p>}
      <Pagination {...result} onPage={changePage} records="событий" />
    </>}
    {selected && <AuditDetails event={selected} onClose={() => setSelected(null)} />}
  </div>;
}
