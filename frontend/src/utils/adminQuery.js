import { roleNames } from './roles.js';

export const auditSort = {
  'createdAt,desc': 'Сначала новые',
  'createdAt,asc': 'Сначала старые',
  'eventType,asc': 'Код события по возрастанию',
  'eventType,desc': 'Код события по убыванию',
  'entityType,asc': 'Код сущности по возрастанию',
  'entityType,desc': 'Код сущности по убыванию',
};

export const userSort = {
  'createdAt,desc': 'Сначала новые',
  'createdAt,asc': 'Сначала старые',
  'fullName,asc': 'По имени от А до Я',
  'fullName,desc': 'По имени от Я до А',
  'email,asc': 'По email по возрастанию',
  'email,desc': 'По email по убыванию',
};

const auditFields = ['search', 'userId', 'eventType', 'entityType', 'entityId', 'correlationId', 'dateFrom', 'dateTo'];

function listQuery(params, sorts) {
  const page = Number(params.get('page'));
  const size = Number(params.get('size'));
  const sort = params.get('sort');
  return {
    page: Number.isInteger(page) && page >= 0 && page <= 2147483647 ? page : 0,
    size: Number.isInteger(size) && size >= 1 && size <= 100 ? size : 20,
    sort: Object.hasOwn(sorts, sort) ? sort : 'createdAt,desc',
  };
}

export function userQuery(params) {
  const search = params.get('search')?.trim();
  const role = params.get('role');
  const active = params.get('active');
  return {
    ...listQuery(params, userSort),
    ...(search && { search }),
    ...(Object.hasOwn(roleNames, role) && { role }),
    ...(['true', 'false'].includes(active) && { active: active === 'true' }),
  };
}

export function auditQuery(params) {
  const query = listQuery(params, auditSort);
  for (const key of auditFields) {
    const value = params.get(key)?.trim();
    if (value) query[key] = value;
  }
  return query;
}

export function adminFilterParams(fields) {
  const params = new URLSearchParams();
  for (const [key, value] of fields) {
    const trimmed = value.trim();
    if (trimmed) params.set(key, trimmed);
  }
  return params;
}

export function toLocalDateInput(value) {
  if (!value) return '';
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return '';
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 19);
}

export function auditFilterParams(fields) {
  const params = adminFilterParams(fields);
  const fieldErrors = {};
  for (const key of ['userId', 'entityId']) {
    if (params.has(key) && !/^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i.test(params.get(key))) {
      fieldErrors[key] = 'Введите полный UUID.';
    }
  }
  for (const key of ['dateFrom', 'dateTo']) {
    if (!params.has(key)) continue;
    const localDate = new Date(params.get(key));
    if (Number.isFinite(localDate.getTime())) params.set(key, localDate.toISOString());
    else fieldErrors[key] = 'Укажите дату и время.';
  }
  if (!fieldErrors.dateFrom && !fieldErrors.dateTo && params.has('dateFrom') && params.has('dateTo') &&
      params.get('dateFrom') > params.get('dateTo')) {
    fieldErrors.dateTo = 'Дата окончания должна быть не раньше даты начала.';
  }
  return { params, error: Object.keys(fieldErrors).length ? { message: 'Проверьте выделенные поля.', fieldErrors } : null };
}
