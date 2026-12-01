import axios from 'axios';
import { normalizeApiError } from './errors.js';

export const api = axios.create({ baseURL: '/api', timeout: 10000, withXSRFToken: false });

let accessToken = null;
let sessionVersion = 0;
let session = { user: null, notice: null };
let refreshRequest = null;
let loggingOut = false;
const listeners = new Set();

export function getSession() {
  return session;
}

export function subscribeSession(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

function setSession(user, notice = null) {
  session = { user, notice };
  listeners.forEach((listener) => listener());
}

function clearSession(notice) {
  sessionVersion += 1;
  accessToken = null;
  setSession(null, notice);
}

export function endRevokedSession(userId) {
  if (session.user?.id === userId) clearSession('Изменения сохранены. Войдите снова.');
}

async function postWithCsrf(path, data) {
  const options = { requiresSession: false, withCredentials: true };
  const { data: csrf } = await api.get('/auth/csrf', options);
  return api.post(path, data, { ...options, headers: { [csrf.headerName]: csrf.token } });
}

export function refreshSession() {
  if (!refreshRequest) {
    const version = sessionVersion;
    refreshRequest = postWithCsrf('/auth/refresh')
      .then(({ data }) => {
        if (version === sessionVersion) {
          accessToken = data.accessToken;
          setSession(data.user);
        }
      })
      .catch((error) => {
        if (error.status === 401 && version === sessionVersion) {
          clearSession(session.user && 'Сессия завершена. Войдите снова.');
        }
        throw error;
      })
      .finally(() => { refreshRequest = null; });
  }
  return refreshRequest;
}

export async function login(email, password) {
  const { data } = await postWithCsrf('/auth/login', { email, password });
  sessionVersion += 1;
  accessToken = data.accessToken;
  setSession(data.user);
}

export async function refreshSwaggerAccess() {
  await refreshSession();
  if (!accessToken || session.user?.mustChangePassword || !session.user?.roles.includes('ADMIN')) {
    throw new Error('Для Swagger требуется учётная запись администратора со сменённым временным паролем.');
  }
  return accessToken;
}

export async function loadCurrentUser(signal) {
  const version = sessionVersion;
  const { data } = await api.get('/auth/me', { signal });
  if (version === sessionVersion) {
    setSession(data);
  }
}

export async function logout() {
  loggingOut = true;
  try {
    // Logout must use the cookie from any rotation already in progress.
    await refreshRequest?.catch(() => {});
    await postWithCsrf('/auth/logout');
    clearSession();
  } finally {
    loggingOut = false;
  }
}

export async function changePassword(currentPassword, newPassword) {
  await api.post('/auth/change-password', { currentPassword, newPassword });
  clearSession('Пароль изменён. Войдите с новым паролем.');
}

api.interceptors.request.use((config) => {
  if (!config.headers.has('X-Correlation-ID') && globalThis.crypto?.randomUUID) {
    config.headers.set('X-Correlation-ID', globalThis.crypto.randomUUID());
  }
  if (config.requiresSession !== false) {
    config.sessionVersion ??= sessionVersion;
    if (accessToken && config.sessionVersion === sessionVersion) {
      config.headers.set('Authorization', `Bearer ${accessToken}`);
    } else {
      config.headers.delete('Authorization');
    }
  }
  return config;
});

api.interceptors.response.use(undefined, async (failure) => {
  const response = failure.response;
  const body = response?.data;
  // An export error still uses the JSON error format.
  const errorBody = typeof Blob !== 'undefined' && body instanceof Blob
    ? await body.text().then(JSON.parse).catch(() => null)
    : body;
  const error = normalizeApiError(failure, errorBody);
  const config = failure.config;
  if (!config || config.requiresSession === false || config.sessionVersion !== sessionVersion || !accessToken) {
    throw error;
  }

  if (error.code === 'PASSWORD_CHANGE_REQUIRED' && session.user && !session.user.mustChangePassword) {
    setSession({ ...session.user, mustChangePassword: true });
  }
  if (error.status !== 401 || error.code === 'INVALID_CREDENTIALS' || loggingOut) {
    throw error;
  }

  const sentCurrentToken = config.headers.get('Authorization') === `Bearer ${accessToken}`;
  if (config.retriedAfterRefresh) {
    if (sentCurrentToken) {
      clearSession('Сессия завершена. Войдите снова.');
    }
    throw error;
  }

  // A delayed 401 may refer to a token that another response already replaced.
  if (sentCurrentToken || refreshRequest) {
    await refreshSession();
  }
  if (config.sessionVersion !== sessionVersion || loggingOut || config.signal?.aborted) {
    throw error;
  }
  return api.request({ ...config, retriedAfterRefresh: true });
});
