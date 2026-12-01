export const sortOptions = {
  'orderDate,desc': 'Сначала новые по дате',
  'orderDate,asc': 'Сначала старые по дате',
  'totalPrice,desc': 'Сумма по убыванию',
  'totalPrice,asc': 'Сумма по возрастанию',
  'customerName,asc': 'Клиент от А до Я',
  'customerName,desc': 'Клиент от Я до А',
};

export const priceOperators = { EQ: 'Равно', GT: 'Больше', GTE: 'Не меньше', LT: 'Меньше', LTE: 'Не больше' };
export const extraFilters = ['customerId', 'bouquetId', 'amountCategory', 'tag', 'priceOperator', 'priceValue', 'dateFrom', 'dateTo'];

export function orderQuery(searchParams) {
  const params = {};
  for (const key of ['search', 'status', 'paid', ...extraFilters]) {
    const value = searchParams.get(key)?.trim();
    if (value) params[key] = value;
  }
  const page = Number(searchParams.get('page'));
  const size = Number(searchParams.get('size'));
  params.archived = searchParams.get('archived') === 'true';
  params.page = Number.isInteger(page) && page >= 0 && page <= 2147483647 ? page : 0;
  params.size = Number.isInteger(size) && size >= 1 && size <= 100 ? size : 20;
  const sort = searchParams.get('sort');
  params.sort = Object.hasOwn(sortOptions, sort) ? sort : 'orderDate,desc';
  return params;
}

export function changeOrderQuery(previous, changes) {
  const next = new URLSearchParams(previous);
  if (!Object.hasOwn(changes, 'page')) next.delete('page');
  for (const [key, value] of Object.entries(changes)) {
    if (value === '' || value == null || (key === 'page' && value === 0)) next.delete(key);
    else next.set(key, value);
  }
  return next;
}

export const lastOrderPage = ({ totalPages }) => Math.max(0, totalPages - 1);
