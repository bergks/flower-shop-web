import assert from 'node:assert/strict';
import { afterEach, test } from 'node:test';
import { AxiosError } from 'axios';
import { api, changePassword, getSession, login, logout, refreshSession } from '../src/api/client.js';

const user = { id: 'employee', roles: ['VIEWER'], mustChangePassword: false };
const tokens = (accessToken) => ({ accessToken, user });
const calls = [];

function mock(responses = {}) {
  calls.length = 0;
  api.defaults.adapter = async (config) => {
    calls.push(config);
    const handler = responses[config.url];
    let data;
    if (handler) {
      data = await handler(config);
    } else if (config.url === '/auth/csrf') {
      data = { headerName: 'X-CSRF-TEST', token: 'csrf' };
    } else if (config.url === '/auth/login') {
      data = tokens('initial');
    } else if (config.url !== '/auth/logout') {
      assert.fail(`Unexpected request ${config.url}`);
    }
    return { data, status: 200, headers: {}, config };
  };
}

function fail(config, status, code, details) {
  throw new AxiosError('Test response', undefined, config, undefined, { status, data: { code, ...details } });
}

const count = (path) => calls.filter(({ url }) => url === path).length;

afterEach(async () => {
  mock();
  await logout();
});

test('restores a session through the CSRF-protected cookie endpoint once', async () => {
  mock({ '/auth/refresh': () => tokens('restored') });
  await Promise.all([refreshSession(), refreshSession()]);
  assert.equal(count('/auth/refresh'), 1);
  const [csrf, refresh] = calls;
  assert.equal(csrf.withCredentials, true);
  assert.equal(refresh.withCredentials, true);
  assert.equal(refresh.headers.get('X-CSRF-TEST'), 'csrf');
  assert.equal(refresh.headers.has('Authorization'), false);
  assert.deepEqual(getSession().user, user);
});

test('shares one rotation across simultaneous and delayed 401 responses', async () => {
  let releaseDelayed;
  const delayed = new Promise((resolve) => { releaseDelayed = resolve; });
  function protectedResource(config) {
    if (config.headers.get('Authorization') === 'Bearer rotated') {
      return 'ok';
    }
    if (config.url === '/slow') {
      return delayed.then(() => fail(config, 401, 'UNAUTHORIZED'));
    }
    return fail(config, 401, 'UNAUTHORIZED');
  }
  mock({ '/auth/refresh': () => tokens('rotated'), '/fast': protectedResource, '/slow': protectedResource });
  await login('employee@example.test', 'test');

  const slow = api.get('/slow');
  await Promise.all([api.get('/fast'), api.get('/fast')]);
  releaseDelayed();
  assert.equal((await slow).data, 'ok');
  assert.equal(count('/auth/refresh'), 1);
  assert.equal(count('/fast'), 4);
  const [first, retry] = calls.filter(({ url }) => url === '/slow');
  assert.equal(first.headers.get('X-Correlation-ID'), retry.headers.get('X-Correlation-ID'));
});

test('a revoked refresh session clears the user and leaves waiting requests failed', async () => {
  mock({
    '/auth/refresh': (config) => fail(config, 401, 'INVALID_REFRESH'),
    '/orders': (config) => fail(config, 401, 'UNAUTHORIZED'),
  });
  await login('employee@example.test', 'test');
  const results = await Promise.allSettled([api.get('/orders'), api.get('/orders')]);
  assert.deepEqual(results.map(({ reason }) => reason.code), ['INVALID_REFRESH', 'INVALID_REFRESH']);
  assert.equal(count('/auth/refresh'), 1);
  assert.equal(count('/orders'), 2);
  assert.equal(getSession().user, null);
});

test('a second 401 ends the session without another refresh', async () => {
  mock({
    '/auth/refresh': () => tokens('rotated'),
    '/orders': (config) => fail(config, 401, 'UNAUTHORIZED'),
  });
  await login('employee@example.test', 'test');
  await assert.rejects(api.get('/orders'), { code: 'UNAUTHORIZED' });
  assert.equal(count('/orders'), 2);
  assert.equal(count('/auth/refresh'), 1);
  assert.equal(getSession().user, null);
});

test('ignores refresh for credential errors and forbidden requests', async () => {
  mock({ '/auth/login': (config) => fail(config, 401, 'INVALID_CREDENTIALS') });
  await assert.rejects(login('employee@example.test', 'wrong'), { code: 'INVALID_CREDENTIALS' });
  assert.equal(count('/auth/refresh'), 0);

  mock({
    '/auth/change-password': (config) => fail(config, 401, 'INVALID_CREDENTIALS'),
    '/admin/users': (config) => fail(config, 403, 'FORBIDDEN'),
    '/orders': (config) => fail(config, 403, 'PASSWORD_CHANGE_REQUIRED'),
  });
  await login('employee@example.test', 'test');
  await assert.rejects(changePassword('wrong', 'new'), { code: 'INVALID_CREDENTIALS' });
  await assert.rejects(api.get('/admin/users'), { code: 'FORBIDDEN' });
  await assert.rejects(api.get('/orders'), { code: 'PASSWORD_CHANGE_REQUIRED' });
  assert.equal(count('/auth/refresh'), 0);
  assert.equal(getSession().user.mustChangePassword, true);
});

test('exposes localized validation errors and the server correlation ID', async () => {
  mock({ '/auth/login': (config) => fail(config, 400, 'VALIDATION_FAILED', {
    fieldErrors: {
      email: 'must be a well-formed email address',
      password: 'размер должен находиться в диапазоне от 0 до 72',
    },
    correlationId: 'test-id',
  }) });
  await assert.rejects(login('invalid', 'test'), {
    fieldErrors: { email: 'Введите корректный email.', password: 'Допустимая длина — до 72 символов.' },
    correlationId: 'test-id',
  });
});

test('logout waits for rotation and successful password change ends the local session', async () => {
  mock({ '/auth/refresh': () => tokens('rotated'), '/auth/change-password': () => undefined });
  await login('employee@example.test', 'test');
  await Promise.all([refreshSession(), logout()]);
  assert.deepEqual(calls.slice(-4).map(({ url }) => url), ['/auth/csrf', '/auth/refresh', '/auth/csrf', '/auth/logout']);
  assert.equal(getSession().user, null);

  await login('employee@example.test', 'test');
  await changePassword('test', 'new');
  assert.equal(getSession().user, null);
  assert.match(getSession().notice, /Пароль изменён/);
});
