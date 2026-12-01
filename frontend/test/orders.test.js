import assert from 'node:assert/strict';
import { afterEach, test } from 'node:test';
import { AxiosError } from 'axios';
import { api } from '../src/api/client.js';
import { archiveOrder, bulkOrders, deleteOrder, restoreOrder, saveTag, updateOrder } from '../src/api/orders.js';
import { changeOrderQuery, lastOrderPage, orderQuery } from '../src/utils/orderQuery.js';
import { bulkFeedback, bulkPayload, canEditNote, orderActions, orderConflict, orderPayload } from '../src/utils/orders.js';

const admin = { id: 'alice', roles: ['ADMIN'] };
const manager = { id: 'bob', roles: ['MANAGER'] };
const viewer = { id: 'eve', roles: ['VIEWER'] };
const order = {
  id: 'id', orderNumber: 'ORD-1', status: 'NEW', archived: false, version: 0,
  customerId: 'customer', bouquetId: 'bouquet', quantity: 1, orderDate: '2026-01-03',
  deliveryDate: null, description: '', paid: false,
};

const defaultAdapter = api.defaults.adapter;
afterEach(() => { api.defaults.adapter = defaultAdapter; });

test('preserves all API filters from the URL, including false and zero values', () => {
  const expected = {
    search: 'Роза', customerId: 'customer', bouquetId: 'bouquet', status: 'NEW',
    paid: 'false', amountCategory: 'LOW', tag: 'срочно', archived: true,
    priceOperator: 'GTE', priceValue: '0', dateFrom: '2026-01-01', dateTo: '2026-01-04',
    sort: 'customerName,asc', page: 2, size: 10,
  };
  assert.deepEqual(orderQuery(new URLSearchParams(expected)), expected);
});

test('starts on the first page when filters or size change and clamps empty pages', () => {
  const original = new URLSearchParams('page=3&size=10&status=NEW&tag=old');
  const changed = changeOrderQuery(original, { status: 'DELIVERED', tag: '', size: 50 });
  assert.deepEqual(orderQuery(changed), { status: 'DELIVERED', archived: false, page: 0, size: 50, sort: 'orderDate,desc' });
  assert.equal(orderQuery(changeOrderQuery(original, { page: 1 })).page, 1);
  assert.equal(orderQuery(new URLSearchParams('page=-8&size=101&sort=foo')).size, 20);
  assert.equal(lastOrderPage({ totalPages: 0 }), 0);
  assert.equal(lastOrderPage({ totalPages: 3 }), 2);
});

test('limits actions by role, archive, order status and note author', () => {
  assert.deepEqual(orderActions(viewer, order), {
    edit: false, details: false, tags: false, notes: false, archive: false, restore: false, delete: false, statuses: [],
  });
  assert.deepEqual(orderActions(manager, order).statuses, ['CONFIRMED', 'CANCELLED']);
  const delivered = { ...order, status: 'DELIVERED' };
  assert.deepEqual(orderActions(manager, delivered), {
    edit: true, details: false, tags: false, notes: true, archive: true, restore: false, delete: false, statuses: [],
  });
  const archived = { ...delivered, archived: true };
  assert.equal(orderActions(manager, archived).delete, false);
  assert.equal(orderActions(admin, archived).delete, true);
  assert.equal(orderActions(manager, archived).restore, true);
  assert.equal(canEditNote(manager, archived, { authorId: manager.id }), false);
  assert.equal(canEditNote(manager, delivered, { authorId: admin.id }), false);
  assert.equal(canEditNote(manager, delivered, { authorId: manager.id }), true);
  assert.equal(canEditNote(admin, delivered, { authorId: manager.id }), true);
});

test('order payload retains exact legacy values when only payment can change', () => {
  const completed = { ...order, status: 'CANCELLED', version: 8 };
  const body = orderPayload({ paid: true, quantity: 2, description: 'ignored' }, completed);
  assert.equal(body.paid, true);
  assert.equal(body.version, 8);
  assert.equal(body.quantity, 1);
  assert.equal(body.description, '');
  const create = orderPayload({ ...order, quantity: '2' });
  assert.equal(create.quantity, 2);
  assert.equal('version' in create, false);
  assert.equal('status' in create, false);
});

test('sends version in the exact location required by each order operation', async () => {
  const calls = [];
  api.defaults.adapter = async (config) => {
    calls.push([config.method, config.url, config.params, config.data ? JSON.parse(config.data) : null]);
    return { data: {}, status: 200, headers: {}, config };
  };
  const body = orderPayload(order, order);
  await updateOrder(order.id, body);
  await archiveOrder(order.id, 0);
  await restoreOrder(order.id, 1);
  await deleteOrder(order.id, 2);
  await saveTag(order.id, { tag: ' срочно ', version: 3 }, true);
  await saveTag(order.id, { tag: 'срочно', version: 4 }, false);
  await bulkOrders(bulkPayload('REMOVE_TAG', [order], ' срочно '));
  assert.deepEqual(calls, [
    ['put', '/orders/id', undefined, body],
    ['delete', '/orders/id', { version: 0 }, null],
    ['post', '/orders/id/restore', { version: 1 }, null],
    ['delete', '/orders/id/permanent', { version: 2 }, null],
    ['post', '/orders/id/tags', undefined, { tag: 'срочно', version: 3 }],
    ['delete', '/orders/id/tags', { tag: 'срочно', version: 4 }, null],
    ['post', '/orders/bulk', undefined, { operation: 'REMOVE_TAG', items: [{ id: 'id', version: 0 }], tag: 'срочно' }],
  ]);
  assert.throws(() => bulkPayload('ARCHIVE', Array(101).fill(order)), RangeError);
});

test('treats a 409 as a reloadable conflict and does not retry the write', async () => {
  let calls = 0;
  api.defaults.adapter = async (config) => {
    calls += 1;
    throw new AxiosError('Test response', undefined, config, undefined, {
      status: 409, data: { code: 'VERSION_CONFLICT', correlationId: 'test-conflict' },
    });
  };
  await assert.rejects(archiveOrder(order.id, 0), (error) => {
    const conflict = orderConflict(error);
    assert.match(conflict.message, /изменён другим пользователем/);
    assert.equal(conflict.correlationId, 'test-conflict');
    return true;
  });
  assert.equal(calls, 1);
  assert.equal(orderConflict({ status: 403 }), null);
});

test('reports partial success and links each failure to its order number and reason', () => {
  const response = {
    succeeded: 1, failed: 2,
    results: [
      { id: 'success', success: true },
      { id: 'id', success: false, code: 'VERSION_CONFLICT' },
      { id: 'missing', success: false, code: 'NOT_FOUND' },
    ],
  };
  const result = bulkFeedback(response, [order, { id: 'missing', orderNumber: 'ORD-3' }]);
  assert.equal(result.summary, 'Успешно: 1. С ошибками: 2.');
  assert.deepEqual(result.failures.map(({ orderNumber, reason }) => [orderNumber, reason]), [
    ['ORD-1', 'Заказ был изменён другим пользователем.'],
    ['ORD-3', 'Заказ не найден.'],
  ]);
});
