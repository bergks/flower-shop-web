import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { getTags, listOrders } from '../api/orders.js';
import { BulkActions, BulkDialog, BulkResults } from '../components/BulkOrders.jsx';
import { FormField } from '../components/FormField.jsx';
import { CategoryBadge, StatusBadge } from '../components/OrderBadges.jsx';
import { OrderFilters } from '../components/OrderFilters.jsx';
import { OrderCsv } from '../components/OrderCsv.jsx';
import { LoadState, Pagination } from '../components/WorkControls.jsx';
import { useAuth } from '../hooks/useAuth.js';
import { useResource } from '../hooks/useResource.js';
import { formatDate, formatMoney } from '../utils/format.js';
import { changeOrderQuery, lastOrderPage, orderQuery } from '../utils/orderQuery.js';
import { canManageOrders } from '../utils/orders.js';

const pageSizes = [10, 20, 50, 100];

function OrderTable({ rows, search, selected, select, selectAll, manage }) {
  const loadTags = useCallback(async (signal) => {
    const entries = [];
    for (let offset = 0; offset < rows.length; offset += 8) {
      const batch = await Promise.all(rows.slice(offset, offset + 8).map(async ({ id }) => [id, (await getTags(id, signal)).tags]));
      entries.push(...batch);
    }
    return Object.fromEntries(entries);
  }, [rows]);
  const tags = useResource(loadTags);
  const returnTo = `/orders${search ? `?${search}` : ''}`;

  return <>
    {tags.error && <LoadState resource={tags} />}
    <div className="table-scroll card" tabIndex={0} role="region" aria-label="Таблица заказов">
      <table className="table orders-table">
        <thead><tr>
          {manage && <th scope="col"><input aria-label="Выбрать все заказы на странице" type="checkbox"
            checked={selected.size === rows.length} onChange={(event) => selectAll(event.target.checked)} /></th>}
          <th scope="col">Заказ</th><th scope="col">Клиент</th><th scope="col">Букет</th>
          <th scope="col">Сумма</th><th scope="col">Даты</th><th scope="col">Статус и оплата</th><th scope="col">Теги</th>
        </tr></thead>
        <tbody>{rows.map((order) => <tr key={order.id}>
          {manage && <td><input aria-label={`Выбрать заказ ${order.orderNumber}`} type="checkbox"
            checked={selected.has(order.id)} onChange={(event) => select(order.id, event.target.checked)} /></td>}
          <td><Link to={`/orders/${order.id}`} state={{ returnTo }}>{order.orderNumber}</Link></td>
          <td>{order.customerName}</td>
          <td>{order.bouquetName}<small className="table-secondary">{order.quantity} шт.</small></td>
          <td><span className="keep-line">{formatMoney(order.totalPrice)}</span>
            <div className="table-secondary"><CategoryBadge category={order.amountCategory} /></div></td>
          <td><span className="keep-line">{formatDate(order.orderDate)}</span>
            <small className="table-secondary keep-line">Доставка {formatDate(order.deliveryDate)}</small></td>
          <td><StatusBadge status={order.status} /><small className="table-secondary">{order.paid ? 'Оплачен' : 'Не оплачен'}</small></td>
          <td>{tags.loading ? <span className="muted" aria-label="Загрузка тегов">…</span> : (
            <div className="work-tags">{tags.data?.[order.id]?.length
              ? tags.data[order.id].map((tag) => <span className="badge badge--neutral" key={tag}>{tag}</span>)
              : '—'}</div>
          )}</td>
        </tr>)}</tbody>
      </table>
    </div>
  </>;
}

export function OrdersPage() {
  const { user } = useAuth();
  const [params, setParams] = useSearchParams();
  const search = params.toString();
  const query = useMemo(() => orderQuery(new URLSearchParams(search)), [search]);
  const load = useCallback((signal) => listOrders(query, signal), [query]);
  const resource = useResource(load);
  const result = resource.data;
  const [selection, setSelection] = useState({ search, ids: new Set() });
  const [operation, setOperation] = useState(null);
  const [bulkResult, setBulkResult] = useState(null);
  const selected = selection.search === search ? selection.ids : new Set();
  const manage = canManageOrders(user);
  const setSelected = (ids) => setSelection({ search, ids });

  function change(values, replace = false) {
    setSelected(new Set());
    setBulkResult(null);
    setParams(changeOrderQuery(params, values), { replace });
  }

  useEffect(() => {
    setSelection({ search, ids: new Set() });
    setOperation(null);
  }, [search]);

  useEffect(() => {
    if (result && result.page > lastOrderPage(result)) {
      const next = changeOrderQuery(new URLSearchParams(search), { page: lastOrderPage(result) });
      setParams(next, { replace: true });
    }
  }, [result, search, setParams]);

  const selectedRows = manage ? (result?.content.filter(({ id }) => selected.has(id)) ?? []) : [];
  const sizeOptions = [...new Set([...pageSizes, query.size])].sort((a, b) => a - b);
  return <div className="work-stack">
    <header className="work-header">
      <h1>Заказы</h1>
      {manage && <Link className="button button--primary" to="/orders/new"
        state={{ returnTo: `/orders${search ? `?${search}` : ''}` }}>Создать заказ</Link>}
    </header>
    <div className="work-actions" aria-label="Раздел заказов">
      <button type="button" className={`button button--${query.archived ? 'secondary' : 'primary'}`}
        aria-pressed={!query.archived} onClick={() => change({ archived: '' })}>Вне архива</button>
      <button type="button" className={`button button--${query.archived ? 'primary' : 'secondary'}`}
        aria-pressed={query.archived} onClick={() => change({ archived: 'true' })}>Архив</button>
    </div>
    <OrderFilters query={query} change={change} disabled={Boolean(operation)} error={resource.error} clear={() => {
      setSelected(new Set());
      setBulkResult(null);
      setParams(query.archived ? { archived: 'true' } : {});
    }} />
    <OrderCsv query={query} manage={manage} onImported={() => {
      setSelected(new Set());
      setBulkResult(null);
      resource.reload();
    }} />
    {bulkResult && <BulkResults result={bulkResult} onClose={() => setBulkResult(null)} />}
    <LoadState resource={resource} loadingText="Загрузка заказов…" />
    {result && result.page <= lastOrderPage(result) && <>
      <div className="work-actions work-list-tools">
        <FormField as="select" label="Заказов на странице" value={query.size} onChange={(event) => change({ size: event.target.value })}>
          {sizeOptions.map((size) => <option key={size} value={size}>{size}</option>)}
        </FormField>
        <button className="button button--secondary" type="button" onClick={() => { setSelected(new Set()); resource.reload(); }}>Обновить список</button>
      </div>
      {selectedRows.length > 0 && <BulkActions orders={selectedRows} user={user} onAction={setOperation} onClear={() => setSelected(new Set())} />}
      {result.content.length ? <OrderTable rows={result.content} search={search} manage={manage} selected={selected}
        selectAll={(checked) => setSelected(new Set(checked ? result.content.map(({ id }) => id) : []))}
        select={(id, checked) => {
          const next = new Set(selected);
          if (checked) next.add(id);
          else next.delete(id);
          setSelected(next);
        }} /> : <p className="empty-state card">Заказы не найдены.</p>}
      <Pagination {...result} onPage={(page) => change({ page })} />
    </>}
    {operation && selectedRows.length > 0 && <BulkDialog operation={operation} orders={selectedRows} user={user}
      onClose={() => setOperation(null)} onDone={(value) => {
        setOperation(null);
        setSelected(new Set());
        setBulkResult(value);
        resource.reload();
      }} />}
  </div>;
}
