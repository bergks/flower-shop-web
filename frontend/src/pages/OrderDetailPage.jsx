import { useCallback, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { getBouquet } from '../api/bouquets.js';
import { getCustomer } from '../api/customers.js';
import { archiveOrder, deleteOrder, getOrder, getTags, restoreOrder, saveTag } from '../api/orders.js';
import { CategoryBadge, StatusBadge } from '../components/OrderBadges.jsx';
import { FormField } from '../components/FormField.jsx';
import { OrderError, OrderForm } from '../components/OrderForm.jsx';
import { OrderNotes } from '../components/OrderNotes.jsx';
import { FormActions, LoadState, Modal } from '../components/WorkControls.jsx';
import { useAuth } from '../hooks/useAuth.js';
import { useResource } from '../hooks/useResource.js';
import { useSubmission } from '../hooks/useSubmission.js';
import { formatDate, formatDateTime, formatMoney } from '../utils/format.js';
import { orderActions, orderConflict } from '../utils/orders.js';

const operations = {
  archive: { title: 'В архив', description: 'Перенести заказ в архив?', run: archiveOrder },
  restore: { title: 'Восстановить', description: 'Вернуть заказ из архива?', run: restoreOrder },
  delete: { title: 'Удалить окончательно', description: 'Удалить заказ и его заметки без возможности восстановления?', run: deleteOrder },
};

function ConfirmOrderAction({ mode, order, onCancel, onSaved, reload }) {
  const operation = operations[mode];
  const { pending, error, submit } = useSubmission();
  return <Modal title={operation.title} onClose={onCancel} pending={pending}>
    <form className="work-stack" onSubmit={(event) => {
      event.preventDefault();
      if (!orderConflict(error)) submit(() => operation.run(order.id, order.version), onSaved);
    }}>
      <p>{operation.description}</p>
      <OrderError error={error} reload={reload} />
      <FormActions label={operation.title} pending={pending} onCancel={onCancel} disabled={Boolean(orderConflict(error))} />
    </form>
  </Modal>;
}

function EditOrderDialog({ order, actions, close, reload }) {
  const submission = useSubmission();
  return <Modal title={actions.details ? 'Редактировать заказ' : 'Изменить оплату'} onClose={close} pending={submission.pending}>
    <OrderForm order={order} transitions={actions.statuses} onSaved={reload} onCancel={close}
      onReload={reload} submission={submission} />
  </Modal>;
}

function OrderContacts({ order }) {
  const loadCustomer = useCallback((signal) => getCustomer(order.customerId, signal), [order.customerId]);
  const loadBouquet = useCallback((signal) => getBouquet(order.bouquetId, signal), [order.bouquetId]);
  const customer = useResource(loadCustomer);
  const bouquet = useResource(loadBouquet);
  return <div className="work-grid order-sections">
    <section className="card work-panel work-stack">
      <h2>Клиент</h2>
      <strong>{order.customerName}</strong>
      <LoadState resource={customer} loadingText="Загрузка контактов…" />
      {customer.data && <dl className="work-data">
        <div><dt>Телефон</dt><dd>{customer.data.phone}</dd></div>
        <div><dt>Email</dt><dd>{customer.data.email}</dd></div>
        {!customer.data.active && <div><dt>Состояние</dt><dd>Неактивен</dd></div>}
      </dl>}
    </section>
    <section className="card work-panel work-stack">
      <h2>Букет</h2>
      <strong>{order.bouquetName}</strong>
      <LoadState resource={bouquet} loadingText="Загрузка букета…" />
      {bouquet.data?.description && <p className="work-text">{bouquet.data.description}</p>}
      {bouquet.data?.active === false && <p className="muted">Букет неактивен</p>}
    </section>
  </div>;
}

function OrderTags({ order, tags, writable, reload }) {
  const [tag, setTag] = useState('');
  const { pending, error, submit } = useSubmission();
  const frozen = pending || Boolean(orderConflict(error));

  function changeTag(value, add) {
    submit(() => saveTag(order.id, { tag: value, version: order.version }, add), reload);
  }

  return <section className="card work-panel work-stack">
    <h2>Теги</h2>
    {tags.length ? <div className="work-tags">{tags.map((value) => <span className="badge badge--neutral" key={value}>
      {value}
      {writable && <button className="tag-remove" type="button" disabled={frozen} aria-label={`Удалить тег ${value}`}
        onClick={() => changeTag(value, false)}>×</button>}
    </span>)}</div> : <p className="muted">Тегов пока нет.</p>}
    <OrderError error={error} reload={reload} />
    {writable && <form className="work-actions tag-form" onSubmit={(event) => {
      event.preventDefault();
      if (!frozen && tag.trim()) changeTag(tag, true);
    }}>
      <FormField label="Новый тег" maxLength={50} required value={tag} disabled={frozen}
        onChange={(event) => setTag(event.target.value)} error={error?.fieldErrors?.tag} />
      <FormActions pending={pending} disabled={frozen || !tag.trim()} label="Добавить тег" />
    </form>}
  </section>;
}

function OrderCard({ snapshot: { order, tags }, user, reload, returnTo }) {
  const [mode, setMode] = useState(null);
  const navigate = useNavigate();
  const actions = orderActions(user, order);
  const close = () => setMode(null);

  return <>
    <header className="work-header">
      <div className="work-stack work-title">
        <h1>Заказ {order.orderNumber}</h1>
        <div className="work-actions">
          <StatusBadge status={order.status} />
          {order.archived && <span className="badge badge--neutral">В архиве</span>}
        </div>
      </div>
      <div className="work-actions">
        {actions.edit && <button className="button button--primary" type="button" onClick={() => setMode('edit')}>
          {actions.details ? 'Редактировать заказ' : 'Изменить оплату'}
        </button>}
        {Object.keys(operations).filter((key) => actions[key]).map((key) => (
          <button key={key} className="button button--secondary" type="button" onClick={() => setMode(key)}>{operations[key].title}</button>
        ))}
        <button className="button button--quiet" type="button" onClick={reload}>Обновить заказ</button>
      </div>
    </header>
    <OrderContacts order={order} />
    <section className="card work-panel work-stack">
      <h2>Детали заказа</h2>
      <dl className="work-data work-grid">
        <div><dt>Количество</dt><dd>{order.quantity} шт.</dd></div>
        <div><dt>Итоговая стоимость</dt><dd>{formatMoney(order.totalPrice)}</dd></div>
        <div><dt>Ценовая категория</dt><dd><CategoryBadge category={order.amountCategory} /></dd></div>
        <div><dt>Оплата</dt><dd>{order.paid ? 'Оплачен' : 'Не оплачен'}</dd></div>
        <div><dt>Дата заказа</dt><dd>{formatDate(order.orderDate)}</dd></div>
        <div><dt>Дата доставки</dt><dd>{formatDate(order.deliveryDate)}</dd></div>
        {order.createdAt && <div><dt>Создан</dt><dd>{formatDateTime(order.createdAt)}</dd></div>}
        {order.updatedAt && <div><dt>Изменён</dt><dd>{formatDateTime(order.updatedAt)}</dd></div>}
      </dl>
      <dl className="work-data"><div><dt>Описание</dt><dd className="work-text">{order.description || '—'}</dd></div></dl>
    </section>
    <OrderTags order={order} tags={tags} writable={actions.tags} reload={reload} />
    <OrderNotes order={order} user={user} />
    {mode === 'edit' && actions.edit && <EditOrderDialog order={order} actions={actions} close={close} reload={reload} />}
    {mode && operations[mode] && actions[mode] && <ConfirmOrderAction mode={mode} order={order} onCancel={close} reload={reload}
      onSaved={mode === 'delete' ? () => navigate(returnTo, { replace: true }) : reload} />}
  </>;
}

export function OrderDetailPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const { state } = useLocation();
  const returnTo = state?.returnTo ?? '/orders';
  const load = useCallback(async (signal) => {
    const [order, tagView] = await Promise.all([getOrder(id, signal), getTags(id, signal)]);
    if (order.version !== tagView.version) {
      throw { message: 'Заказ изменился во время загрузки. Повторите загрузку.' };
    }
    return { order, tags: tagView.tags };
  }, [id]);
  const resource = useResource(load);

  return <div className="work-stack">
    <div><Link to={returnTo}>К списку заказов</Link></div>
    {!resource.data && <h1>Карточка заказа</h1>}
    <LoadState resource={resource} loadingText="Загрузка заказа…" />
    {resource.data && <OrderCard snapshot={resource.data} user={user} reload={resource.reload} returnTo={returnTo} />}
  </div>;
}
