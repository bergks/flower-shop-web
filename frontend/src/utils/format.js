const currency = new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB' });
const date = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeZone: 'UTC' });
const dateTime = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' });

export const formatMoney = (value) => currency.format(value);
export const formatDate = (value) => value ? date.format(new Date(value)) : '—';
export const formatDateTime = (value) => value ? dateTime.format(new Date(value)) : '—';
