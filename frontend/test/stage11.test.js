import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';
import { createElement as element } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import react from '@vitejs/plugin-react';
import { createServer } from 'vite';
import { saveUser } from '../src/api/admin.js';
import { api, login } from '../src/api/client.js';
import { exportOrders, importOrders } from '../src/api/orders.js';
import { auditFilterParams, auditQuery, toLocalDateInput, userQuery } from '../src/utils/adminQuery.js';
import { temporaryPasswordError, userUpdateRevokesSessions } from '../src/utils/adminUsers.js';
import { canApplyImport, changeImport, csvFilename, exportOrderParams, initialImport } from '../src/utils/orderCsv.js';
import { orderQuery } from '../src/utils/orderQuery.js';

let vite;
let AnalyticsSummary;
let AppRoutes;
let AuthContext;
let OrderCsvResults;

before(async () => {
  vite = await createServer({ configFile: false, plugins: [react()], server: { middlewareMode: true, ws: false }, appType: 'custom' });
  ({ AnalyticsSummary } = await vite.ssrLoadModule('/src/pages/AnalyticsPage.jsx'));
  ({ AuthContext } = await vite.ssrLoadModule('/src/context/AuthContext.jsx'));
  ({ AppRoutes } = await vite.ssrLoadModule('/src/routes/AppRoutes.jsx'));
  ({ OrderCsvResults } = await vite.ssrLoadModule('/src/components/OrderCsv.jsx'));
});

after(async () => { await vite?.close(); });

test('экспорт сохраняет фильтры, архивность и сортировку, исключает пагинацию', () => {
  const query = orderQuery(new URLSearchParams({
    search: 'розы', paid: 'false', archived: 'true', status: 'DELIVERED', tag: 'срочно',
    customerId: 'customer', bouquetId: 'bouquet', amountCategory: 'HIGH', priceOperator: 'GTE',
    priceValue: '0', dateFrom: '2026-01-01', dateTo: '2026-03-01', page: '4', size: '10', sort: 'totalPrice,desc',
  }));
  assert.deepEqual(exportOrderParams(query), {
    search: 'розы', paid: 'false', archived: true, status: 'DELIVERED', tag: 'срочно', customerId: 'customer',
    bouquetId: 'bouquet', amountCategory: 'HIGH', priceOperator: 'GTE', priceValue: '0',
    dateFrom: '2026-01-01', dateTo: '2026-03-01', sort: 'totalPrice,desc',
  });
  assert.equal(csvFilename("attachment; filename=orders.csv; filename*=UTF-8''%D0%97%D0%B0%D0%BA%D0%B0%D0%B7%D1%8B.csv"), 'Заказы.csv');
  assert.equal(csvFilename('attachment; filename="orders.csv"'), 'orders.csv');
  assert.equal(csvFilename(), 'orders.csv');
});

test('бинарный экспорт проходит через обновление JWT и сохраняет имя файла', async () => {
  const original = api.defaults.adapter;
  const file = new Blob(['orderNumber\r\nORD-1']);
  const tokens = [];
  api.defaults.adapter = async (config) => {
    const success = (data, headers = {}) => ({ data, config, status: 200, headers });
    if (config.url === '/auth/csrf') return success({ headerName: 'X-CSRF-TOKEN', token: 'csrf' });
    if (config.url === '/auth/login') return success({ accessToken: 'old', user: { id: 'test' } });
    if (config.url === '/auth/refresh') return success({ accessToken: 'new', user: { id: 'test' } });
    assert.equal(config.url, '/orders/export');
    assert.equal(config.responseType, 'blob');
    assert.deepEqual(config.params, { archived: false });
    tokens.push(config.headers.get('Authorization'));
    if (tokens.length === 1) {
      throw { config, response: { status: 401, data: new Blob(['{"code":"INVALID_ACCESS"}']), headers: {} } };
    }
    return success(file, { 'content-disposition': 'attachment; filename="test.csv"' });
  };
  try {
    await login('test@example.test', 'test');
    const { data, disposition } = await exportOrders({ archived: false });
    assert.equal(data, file);
    assert.equal(csvFilename(disposition), 'test.csv');
    assert.deepEqual(tokens, ['Bearer old', 'Bearer new']);
  } finally {
    api.defaults.adapter = original;
  }
});

test('проверка и применение передают один файл и режим как multipart', async () => {
  const original = api.defaults.adapter;
  const requests = [];
  api.defaults.adapter = async (config) => {
    requests.push(config);
    return { data: { total: 1 }, config, status: 200, headers: {} };
  };
  try {
    const file = new File(['header'], 'orders.csv');
    await importOrders('preview', file, 'UPSERT');
    await importOrders('apply', file, 'UPSERT');
    assert.deepEqual(requests.map(({ url }) => url), ['/orders/import/preview', '/orders/import/apply']);
    for (const { data } of requests) {
      assert.equal(data.get('file'), file);
      assert.equal(data.get('mode'), 'UPSERT');
    }
  } finally {
    api.defaults.adapter = original;
  }
});

test('импорт требует успешной проверки и сбрасывает её при замене файла или режима', () => {
  const file = { name: 'first.csv' };
  const selected = changeImport(initialImport, { type: 'file', value: file });
  assert.equal(canApplyImport(selected), false);
  const rejected = changeImport(selected, { type: 'preview', value: { created: 0, updated: 0, failed: 2 } });
  assert.equal(canApplyImport(rejected), false);
  const checked = changeImport(selected, { type: 'preview', value: { created: 0, updated: 1, failed: 1 } });
  assert.equal(canApplyImport(checked), true);
  const applied = changeImport(checked, { type: 'apply', value: { created: 0, updated: 0, failed: 2 } });
  assert.equal(canApplyImport(applied), false);
  for (const change of [{ type: 'mode', value: 'UPSERT' }, { type: 'file', value: { name: 'second.csv' } }]) {
    assert.equal(canApplyImport(changeImport(checked, change)), false);
    assert.equal(changeImport(applied, change).applied, null);
  }
});

test('показывает фактический частичный импорт, присвоенный номер и причину отказа', () => {
  const result = {
    total: 2, created: 1, updated: 0, failed: 1,
    rows: [
      { row: 2, action: 'CREATE', orderNumber: 'ORD-000023', data: { quantity: 1, status: 'NEW' }, errors: [] },
      { row: 3, action: 'ERROR', data: null, errors: [{ field: 'version', code: 'VERSION_CONFLICT' }] },
    ],
  };
  const markup = renderToStaticMarkup(element(OrderCsvResults, { result, phase: 'apply' }));
  assert.match(markup, /Импорт выполнен частично/);
  assert.match(markup, /ORD-000023/);
  assert.match(markup, /Данные изменились/);
});

test('пустая аналитика показывает нули, прочерки для отсутствующих сумм и состояние без заказов', () => {
  const markup = renderToStaticMarkup(element(AnalyticsSummary, { summary: {
    metrics: { totalOrders: 0, nonArchivedOrders: 0, archivedOrders: 0, paidOrders: 0, averageOrderPrice: null },
    byStatus: [{ status: 'NEW', count: 0 }], byBouquet: null, mostPopularBouquet: null,
  } }));
  assert.match(markup, /Всего заказов<\/dt><dd>0<\/dd>/);
  assert.match(markup, /Средняя стоимость заказа<\/dt><dd>—<\/dd>/);
  assert.match(markup, /Заказов пока нет/);
  assert.doesNotMatch(markup, /recharts|NaN/);
});

test('административные фильтры сохраняют false и передают границы с часовым поясом', () => {
  assert.deepEqual(userQuery(new URLSearchParams('search=%20Ab%20&role=MANAGER&active=false&page=2&size=10&sort=email,asc')), {
    search: 'Ab', role: 'MANAGER', active: false, page: 2, size: 10, sort: 'email,asc',
  });
  const uuid = '53554101-53df-4d15-b69b-84977312fb84';
  const local = '2026-12-01T10:15:30';
  const { params, error } = auditFilterParams(Object.entries({
    search: ' updated ', userId: uuid, eventType: 'UPDATE', entityType: 'USER_ACCOUNT', entityId: uuid,
    correlationId: 'test-42', dateFrom: local, dateTo: '2026-12-02T10:15:30', size: '10', sort: 'eventType,asc',
  }));
  assert.equal(error, null);
  assert.deepEqual(auditQuery(params), {
    page: 0, size: 10, sort: 'eventType,asc', search: 'updated', userId: uuid, entityId: uuid, eventType: 'UPDATE',
    entityType: 'USER_ACCOUNT', correlationId: 'test-42', dateFrom: new Date(local).toISOString(),
    dateTo: new Date('2026-12-02T10:15:30').toISOString(),
  });
  assert.equal(toLocalDateInput(params.get('dateFrom')), local);
  assert.match(auditFilterParams([['userId', 'bad']]).error.fieldErrors.userId, /UUID/);
  assert.match(auditFilterParams([['dateFrom', '2026-12-02'], ['dateTo', '2026-12-01']]).error.fieldErrors.dateTo, /окончания/);
});

test('маршруты и кнопки CSV соблюдают роли VIEWER, MANAGER и ADMIN', () => {
  const route = (role, path) => renderToStaticMarkup(element(MemoryRouter, { initialEntries: [path] },
    element(AuthContext.Provider, { value: { user: { id: 'user-id', roles: [role], fullName: 'Тест' } } }, element(AppRoutes))));
  for (const role of ['VIEWER', 'MANAGER', 'ADMIN']) {
    const orders = route(role, '/orders');
    assert.match(orders, /Экспорт CSV/);
    assert.equal(orders.includes('Импорт CSV'), role !== 'VIEWER');
    assert.match(route(role, '/analytics'), /Загрузка аналитики/);
    if (role === 'ADMIN') {
      assert.match(route(role, '/admin/users'), /<h1>Пользователи<\/h1>/);
      assert.match(route(role, '/admin/audit'), /<h1>Журнал аудита<\/h1>/);
    } else {
      assert.match(route(role, '/admin/users'), /Доступ ограничен/);
      assert.match(route(role, '/admin/audit'), /Доступ ограничен/);
    }
  }
});

test('административные ошибки локализованы, конфликт email привязан к полю', async () => {
  const original = api.defaults.adapter;
  try {
    for (const [status, code, message] of [
      [409, 'EMAIL_ALREADY_EXISTS', /email уже существует/],
      [400, 'LAST_ACTIVE_ADMIN', /активный администратор/],
      [400, 'SELF_ADMIN_CHANGE', /свою учётную запись/],
      [403, 'FORBIDDEN', /нет доступа/],
    ]) {
      api.defaults.adapter = async (config) => {
        throw { config, response: { status, data: { code, correlationId: 'admin-error' } } };
      };
      await assert.rejects(saveUser('uuid', {}), (error) => {
        assert.match(error.message, message);
        assert.equal(error.correlationId, 'admin-error');
        if (status === 409) assert.equal(error.fieldErrors.email, error.message);
        return true;
      });
    }
  } finally {
    api.defaults.adapter = original;
  }
});

test('ограничения временного пароля и причины отзыва своей сессии совпадают с API', () => {
  assert.equal(temporaryPasswordError('тестовый-пароль22'), null);
  assert.ok(temporaryPasswordError('x'.repeat(11)));
  assert.ok(temporaryPasswordError('ё'.repeat(37)));
  const user = { roles: ['ADMIN', 'MANAGER'], email: 'admin@example.test', active: true };
  assert.equal(userUpdateRevokesSessions(user, { ...user, fullName: 'Другое имя', roles: ['MANAGER', 'ADMIN'] }), false);
  assert.equal(userUpdateRevokesSessions(user, { ...user, email: 'renamed@example.test' }), true);
  assert.equal(userUpdateRevokesSessions(user, { ...user, roles: ['ADMIN'] }), true);
});
