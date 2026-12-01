import { api } from './client.js';

export async function listCustomers(signal) {
  return (await api.get('/customers', { signal })).data;
}

export async function getCustomer(id, signal) {
  return (await api.get(`/customers/${id}`, { signal })).data;
}

export async function saveCustomer(id, fields) {
  const { fullName, phone, email } = fields;
  const body = { fullName: fullName.trim(), phone: phone.trim(), email: email.trim() };
  return (await (id ? api.put(`/customers/${id}`, body) : api.post('/customers', body))).data;
}

export async function setCustomerActive(id, active) {
  return (await api.post(`/customers/${id}/${active ? 'activate' : 'deactivate'}`)).data;
}
