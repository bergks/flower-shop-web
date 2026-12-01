import { api } from './client.js';

export async function listBouquets(signal) {
  return (await api.get('/bouquets', { signal })).data;
}

export async function getBouquet(id, signal) {
  return (await api.get(`/bouquets/${id}`, { signal })).data;
}

export async function saveBouquet(id, { name, description, price }) {
  const body = { name: name.trim(), description: description || null, price: Number(price) };
  return (await (id ? api.put(`/bouquets/${id}`, body) : api.post('/bouquets', body))).data;
}

export async function setBouquetActive(id, active) {
  return (await api.post(`/bouquets/${id}/${active ? 'activate' : 'deactivate'}`)).data;
}
