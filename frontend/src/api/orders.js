import { api } from './client.js';

const orderPath = (id) => `/orders/${encodeURIComponent(id)}`;

export async function listOrders(params, signal) {
  return (await api.get('/orders', { params, signal })).data;
}

export async function exportOrders(params) {
  const { data, headers } = await api.get('/orders/export', { params, responseType: 'blob' });
  return { data, disposition: headers['content-disposition'] };
}

export async function importOrders(phase, file, mode) {
  const body = new FormData();
  body.append('file', file);
  body.append('mode', mode);
  return (await api.post(`/orders/import/${phase}`, body, { timeout: 120000 })).data;
}

export async function getOrder(id, signal) {
  return (await api.get(orderPath(id), { signal })).data;
}

export async function createOrder(body) {
  return (await api.post('/orders', body)).data;
}

export async function updateOrder(id, body) {
  return (await api.put(orderPath(id), body)).data;
}

export async function archiveOrder(id, version) {
  return (await api.delete(orderPath(id), { params: { version } })).data;
}

export async function restoreOrder(id, version) {
  return (await api.post(`${orderPath(id)}/restore`, null, { params: { version } })).data;
}

export async function deleteOrder(id, version) {
  await api.delete(`${orderPath(id)}/permanent`, { params: { version } });
}

export async function getTags(id, signal) {
  return (await api.get(`${orderPath(id)}/tags`, { signal })).data;
}

export async function saveTag(id, { tag, version }, add) {
  const path = `${orderPath(id)}/tags`;
  const body = { tag: tag.trim(), version };
  return (await (add ? api.post(path, body) : api.delete(path, { params: body }))).data;
}

export async function listNotes(id, signal) {
  return (await api.get(`${orderPath(id)}/notes`, { signal })).data;
}

export async function saveNote(id, noteId, body) {
  const path = `${orderPath(id)}/notes`;
  return (await (noteId ? api.put(`${path}/${noteId}`, body) : api.post(path, body))).data;
}

export async function deleteNote(id, noteId) {
  await api.delete(`${orderPath(id)}/notes/${noteId}`);
}

export async function bulkOrders(body) {
  return (await api.post('/orders/bulk', body)).data;
}
