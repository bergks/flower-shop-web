import { useState } from 'react';
import { bulkOrders } from '../api/orders.js';
import { useSubmission } from '../hooks/useSubmission.js';
import { bulkFeedback, bulkPayload, orderActions, statuses } from '../utils/orders.js';
import { Feedback } from './Feedback.jsx';
import { FormField } from './FormField.jsx';
import { FormActions, Modal } from './WorkControls.jsx';

const labels = {
  ARCHIVE: 'В архив',
  RESTORE: 'Восстановить',
  CHANGE_STATUS: 'Изменить статус',
  ADD_TAG: 'Добавить тег',
  REMOVE_TAG: 'Удалить тег',
};

export function BulkActions({ orders, user, onAction, onClear }) {
  const actions = orders.map((order) => orderActions(user, order));
  const allowed = {
    ARCHIVE: actions.some(({ archive }) => archive),
    RESTORE: actions.some(({ restore }) => restore),
    CHANGE_STATUS: actions.some((action) => action.statuses.length > 0),
    ADD_TAG: actions.some(({ tags }) => tags),
    REMOVE_TAG: actions.some(({ tags }) => tags),
  };
  return <div className="work-actions bulk-actions">
    <strong>Выбрано {orders.length} из 100</strong>
    {Object.entries(labels).map(([key, label]) => (
      <button key={key} className="button button--secondary" type="button" disabled={!allowed[key]} onClick={() => onAction(key)}>{label}</button>
    ))}
    <button className="button button--quiet" type="button" onClick={onClear}>Снять выделение</button>
  </div>;
}

export function BulkDialog({ operation, orders, user, onClose, onDone }) {
  const [value, setValue] = useState('');
  const { pending, error, submit } = useSubmission();
  const targets = new Set(orders.flatMap((order) => orderActions(user, order).statuses));
  const changesStatus = operation === 'CHANGE_STATUS';
  const usesTag = operation === 'ADD_TAG' || operation === 'REMOVE_TAG';

  return <Modal title={labels[operation]} onClose={onClose} pending={pending}>
    <form className="work-stack" onSubmit={(event) => {
      event.preventDefault();
      submit(() => bulkOrders(bulkPayload(operation, orders, value)), (result) => onDone(bulkFeedback(result, orders)));
    }}>
      <p>Выбрано заказов: {orders.length}. Сервер проверит каждый заказ отдельно.</p>
      <Feedback error={error} />
      {changesStatus && <FormField as="select" label="Новый статус" required value={value} disabled={pending}
        onChange={(event) => setValue(event.target.value)} error={error?.fieldErrors?.status}>
        <option value="">Выберите статус</option>
        {[...targets].map((status) => <option key={status} value={status}>{statuses[status]}</option>)}
      </FormField>}
      {usesTag && <FormField label="Тег" required maxLength={50} value={value} disabled={pending}
        onChange={(event) => setValue(event.target.value)} error={error?.fieldErrors?.tag} />}
      <FormActions onCancel={onClose} pending={pending} label="Выполнить"
        disabled={(usesTag || changesStatus) && !value.trim()} />
    </form>
  </Modal>;
}

export function BulkResults({ result, onClose }) {
  return <div className="work-panel card">
    <Feedback message={result.summary} />
    {result.failures.length > 0 && <ul className="bulk-errors">{result.failures.map(({ id, orderNumber, reason }) => (
      <li key={id}><strong>{orderNumber}</strong> — {reason}</li>
    ))}</ul>}
    <button className="button button--quiet" type="button" onClick={onClose}>Закрыть результат</button>
  </div>;
}
