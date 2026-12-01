import { api } from './client.js';

const userPath = (id) => `/admin/users/${encodeURIComponent(id)}`;

export async function listUsers(params, signal) {
  return (await api.get('/admin/users', { params, signal })).data;
}

export async function getUser(id, signal) {
  return (await api.get(userPath(id), { signal })).data;
}

export async function saveUser(id, body) {
  return (await (id ? api.put(userPath(id), body) : api.post('/admin/users', body))).data;
}

export async function resetUserPassword(id, temporaryPassword) {
  await api.post(`${userPath(id)}/reset-password`, { temporaryPassword });
}

export async function listAudit(params, signal) {
  return (await api.get('/admin/audit', { params, signal })).data;
}
