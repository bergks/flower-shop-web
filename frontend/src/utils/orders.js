export const statuses = {
  NEW: 'Новый',
  CONFIRMED: 'Подтверждён',
  IN_DELIVERY: 'В доставке',
  DELIVERED: 'Доставлен',
  CANCELLED: 'Отменён',
};

export const categories = { LOW: 'Низкая', MEDIUM: 'Средняя', HIGH: 'Высокая' };

const transitions = {
  NEW: ['CONFIRMED', 'CANCELLED'],
  CONFIRMED: ['IN_DELIVERY', 'CANCELLED'],
  IN_DELIVERY: ['DELIVERED', 'CANCELLED'],
  DELIVERED: [],
  CANCELLED: [],
};

export const isFinished = (status) => status === 'DELIVERED' || status === 'CANCELLED';
export const isAdmin = (user) => user.roles.includes('ADMIN');
export const canManageOrders = (user) => isAdmin(user) || user.roles.includes('MANAGER');

export function orderActions(user, order) {
  const writable = canManageOrders(user) && !order.archived;
  const finished = isFinished(order.status);
  return {
    edit: writable,
    details: writable && !finished,
    tags: writable && !finished,
    notes: writable,
    archive: writable && finished,
    restore: canManageOrders(user) && order.archived,
    delete: isAdmin(user) && order.archived,
    statuses: writable ? transitions[order.status] : [],
  };
}

export function canEditNote(user, order, note) {
  return orderActions(user, order).notes && (isAdmin(user) || note.authorId === user.id);
}

export function orderPayload(fields, order) {
  if (order && isFinished(order.status)) {
    const { customerId, bouquetId, quantity, orderDate, deliveryDate, description, status, version } = order;
    return { customerId, bouquetId, quantity, orderDate, deliveryDate, description, status, version, paid: fields.paid };
  }
  const { customerId, bouquetId, quantity, orderDate, deliveryDate, description, paid, status } = fields;
  return {
    customerId, bouquetId, quantity: Number(quantity), orderDate,
    deliveryDate: deliveryDate || null, description: description || null, paid,
    ...(order && { status, version: order.version }),
  };
}

export function orderConflict(error) {
  return error?.status === 409
    ? { ...error, message: 'Заказ был изменён другим пользователем. Загрузите актуальные данные.' }
    : null;
}

export function bulkPayload(operation, orders, value) {
  if (!orders.length || orders.length > 100) throw new RangeError('Выберите от 1 до 100 заказов.');
  return {
    operation,
    items: orders.map(({ id, version }) => ({ id, version })),
    ...(operation === 'CHANGE_STATUS' && { status: value }),
    ...(['ADD_TAG', 'REMOVE_TAG'].includes(operation) && { tag: value.trim() }),
  };
}

export function bulkFeedback({ succeeded, failed, results }, orders) {
  const numbers = new Map(orders.map(({ id, orderNumber }) => [id, orderNumber]));
  const reasons = {
    VERSION_CONFLICT: 'Заказ был изменён другим пользователем.',
    CONFLICT: 'Заказ был изменён другим пользователем.',
    NOT_FOUND: 'Заказ не найден.',
    INTERNAL_ERROR: 'Сервер не смог обработать заказ.',
  };
  const rules = {
    'Only delivered or cancelled orders can be archived': 'В архив можно перенести доставленные и отменённые заказы.',
    'Order is not archived': 'Заказ уже находится вне архива.',
    'Archived orders cannot be edited': 'Заказ находится в архиве.',
    'Invalid order status transition': 'Недопустимый переход между статусами.',
    'Tags of archived or finished orders are read-only': 'Теги завершённых и архивных заказов доступны для чтения.',
  };
  return {
    summary: `Успешно: ${succeeded}. С ошибками: ${failed}.`,
    failures: results.filter(({ success }) => !success).map(({ id, code, message }) => ({
      id,
      orderNumber: numbers.get(id) ?? id,
      reason: reasons[code] ?? rules[message] ?? 'Не удалось обработать заказ.',
    })),
  };
}
