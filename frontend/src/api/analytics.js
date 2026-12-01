import { api } from './client.js';

export async function getAnalytics(signal) {
  return (await api.get('/analytics/summary', { signal })).data;
}
