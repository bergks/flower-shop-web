import { useState } from 'react';
import { listBouquets } from '../api/bouquets.js';
import { listCustomers } from '../api/customers.js';
import { createOrder, updateOrder } from '../api/orders.js';
import { useResource } from '../hooks/useResource.js';
import { useSubmission } from '../hooks/useSubmission.js';
import { formatMoney } from '../utils/format.js';
import { isFinished, orderConflict, orderPayload, statuses } from '../utils/orders.js';
import { Feedback } from './Feedback.jsx';
import { FormField } from './FormField.jsx';
import { FormActions, LoadState } from './WorkControls.jsx';

function today() {
  const date = new Date();
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}

export function OrderError({ error, reload }) {
  const conflict = reload && orderConflict(error);
  return <>
    <Feedback error={conflict ?? error} />
    {conflict && <button className="button button--secondary" type="button" onClick={reload}>Загрузить актуальные данные</button>}
  </>;
}

function OrderFields({ order, transitions, fields, field, error, disabled, busy, onCancel }) {
  const customers = useResource(listCustomers);
  const bouquets = useResource(listBouquets);
  const customerOptions = customers.data?.filter(({ id, active }) => active || id === order?.customerId);
  const bouquetOptions = bouquets.data?.filter(({ id, active }) => active || id === order?.bouquetId);
  const chosenBouquet = bouquetOptions?.find(({ id }) => id === fields.bouquetId);
  const validQuantity = Number.isInteger(Number(fields.quantity)) && fields.quantity >= 1 && fields.quantity <= 999;
  const total = order && fields.bouquetId === order.bouquetId && Number(fields.quantity) === order.quantity
    ? order.totalPrice : chosenBouquet && validQuantity ? chosenBouquet.price * Number(fields.quantity) : null;

  return <>
    <LoadState resource={customers} loadingText="Загрузка клиентов…" />
    <LoadState resource={bouquets} loadingText="Загрузка букетов…" />
    {customerOptions && bouquetOptions && <>
      {(!customerOptions.length || !bouquetOptions.length) &&
        <p className="muted">Для заказа нужны активный клиент и активный букет.</p>}
      <fieldset className="form-fields" disabled={disabled}>
        <div className="work-grid">
          <FormField as="select" label="Клиент" required {...field('customerId')}>
            <option value="">Выберите клиента</option>
            {customerOptions.map(({ id, fullName, active }) => <option key={id} value={id}>{fullName}{!active && ' (неактивен)'}</option>)}
          </FormField>
          <FormField as="select" label="Букет" required {...field('bouquetId')}>
            <option value="">Выберите букет</option>
            {bouquetOptions.map(({ id, name, active }) => <option key={id} value={id}>{name}{!active && ' (неактивен)'}</option>)}
          </FormField>
          <FormField type="number" label="Количество" required min={1} max={999} step={1} {...field('quantity')} />
          <FormField type="date" label="Дата заказа" required max={today()} {...field('orderDate')} />
          <FormField type="date" label="Дата доставки" min={fields.orderDate || undefined} {...field('deliveryDate')} />
          {order && <FormField as="select" label="Статус" {...field('status')}>
            {[order.status, ...transitions].map((status) => <option value={status} key={status}>{statuses[status]}</option>)}
          </FormField>}
        </div>
        <FormField as="textarea" label="Описание" rows={3} maxLength={1000} {...field('description')} />
        <label className="work-check"><input type="checkbox" checked={fields.paid} onChange={field('paid').onChange} /> Оплачен</label>
        {error?.fieldErrors?.paid && <p className="field__error">{error.fieldErrors.paid}</p>}
        {total != null && <p>Предварительная стоимость <strong>{formatMoney(total)}</strong></p>}
      </fieldset>
    </>}
    <FormActions onCancel={onCancel} pending={busy} label={order ? 'Сохранить' : 'Создать заказ'}
      disabled={disabled || !customerOptions?.length || !bouquetOptions?.length} />
  </>;
}

export function OrderForm({ order, transitions, onSaved, onCancel, onReload, submission }) {
  const ownSubmission = useSubmission();
  const { pending, error, submit } = submission ?? ownSubmission;
  const [fields, setFields] = useState(() => ({
    customerId: order?.customerId ?? '',
    bouquetId: order?.bouquetId ?? '',
    quantity: order?.quantity ?? 1,
    orderDate: order?.orderDate ?? today(),
    deliveryDate: order?.deliveryDate ?? '',
    description: order?.description ?? '',
    paid: order?.paid ?? false,
    status: order?.status ?? 'NEW',
  }));
  const frozen = pending || Boolean(onReload && orderConflict(error));

  const field = (key) => ({
    value: fields[key],
    error: error?.fieldErrors?.[key],
    onChange: (event) => {
      const { checked, value } = event.target;
      setFields((previous) => ({ ...previous, [key]: key === 'paid' ? checked : value }));
    },
  });

  return <form className="work-stack" onSubmit={(event) => {
    event.preventDefault();
    if (frozen) return;
    const body = orderPayload(fields, order);
    submit(() => order ? updateOrder(order.id, body) : createOrder(body), onSaved);
  }}>
    <OrderError error={error} reload={onReload} />
    {order && isFinished(order.status) ? <>
      <label className="work-check"><input type="checkbox" checked={fields.paid} disabled={frozen}
        onChange={field('paid').onChange} /> Оплачен</label>
      <FormActions pending={pending} onCancel={onCancel} disabled={frozen} />
    </> : <OrderFields order={order} transitions={transitions} fields={fields} field={field}
      error={error} disabled={frozen} busy={pending} onCancel={onCancel} />}
  </form>;
}
