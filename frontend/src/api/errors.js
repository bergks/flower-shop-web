const messages = {
  VALIDATION_FAILED: 'Проверьте выделенные поля.',
  INVALID_CREDENTIALS: 'Неверный email или пароль, либо вход временно недоступен.',
  UNAUTHORIZED: 'Войдите в систему, чтобы продолжить.',
  INVALID_ACCESS: 'Войдите в систему, чтобы продолжить.',
  INVALID_REFRESH: 'Сессия завершена. Войдите снова.',
  CSRF_REJECTED: 'Не удалось подтвердить запрос. Повторите попытку.',
  PASSWORD_CHANGE_REQUIRED: 'Сначала смените временный пароль.',
  PASSWORD_POLICY: 'Пароль должен содержать минимум 12 символов и занимать не более 72 байт UTF-8.',
  PASSWORD_UNCHANGED: 'Новый пароль должен отличаться от текущего.',
  FORBIDDEN: 'У вас нет доступа к этому разделу.',
  NOT_FOUND: 'Запрошенные данные не найдены.',
  CONFLICT: 'Данные изменились. Обновите их и повторите операцию.',
  VERSION_CONFLICT: 'Данные изменились. Обновите их и повторите операцию.',
  EMAIL_ALREADY_EXISTS: 'Пользователь с таким email уже существует.',
  USER_NOT_FOUND: 'Пользователь не найден.',
  SELF_ADMIN_CHANGE: 'Нельзя отключить свою учётную запись или снять с себя роль администратора.',
  LAST_ACTIVE_ADMIN: 'В системе должен остаться хотя бы один активный администратор.',
  INVALID_CSV: 'Проверьте формат CSV и ограничения файла.',
};

const ruleMessages = {
  'Order date cannot be in the future': 'Дата заказа не может быть в будущем.',
  'Delivery date cannot precede order date': 'Дата доставки должна быть не раньше даты заказа.',
  'Invalid order status transition': 'Недопустимый переход между статусами.',
  'Order total exceeds maximum': 'Сумма заказа превышает допустимый максимум.',
  'Inactive customer cannot be used for an order': 'Клиент неактивен. Выберите другого клиента или обновите справочник.',
  'Inactive bouquet cannot be used for an order': 'Букет неактивен. Выберите другой букет или обновите справочник.',
  'Archived order notes are read-only': 'Заметки архивного заказа доступны для чтения.',
  'Archived orders cannot be edited': 'Архивный заказ доступен для чтения.',
  'Finished orders cannot be edited': 'У завершённого заказа можно изменить только оплату.',
  'Tags of archived or finished orders are read-only': 'Теги завершённых и архивных заказов доступны для чтения.',
  'priceOperator and priceValue must be provided together': 'Укажите условие сравнения и сумму.',
  'dateFrom must not be later than dateTo': 'Дата начала должна быть не позже даты окончания.',
  'CSV file is empty': 'Файл CSV пуст.',
  'CSV file cannot exceed 5 MB': 'Размер CSV не должен превышать 5 МиБ.',
  'CSV file cannot contain more than 1000 data records': 'CSV должен содержать не более 1000 записей.',
  'CSV file contains no data records': 'Добавьте в CSV хотя бы одну запись.',
  'CSV header is missing': 'В CSV отсутствует строка заголовков.',
  'CSV header contains unknown, blank or duplicate columns': 'В заголовках CSV есть неизвестные, пустые или повторяющиеся столбцы.',
  'CSV header must contain customerId, bouquetId, quantity and orderDate': 'В заголовках CSV обязательны customerId, bouquetId, quantity и orderDate.',
  'Invalid CSV syntax or UTF-8 encoding': 'Проверьте синтаксис CSV и кодировку UTF-8.',
  'New orders must have status NEW': 'Новые заказы должны иметь статус «Новый».',
  'Customer not found': 'Клиент не найден.',
  'Bouquet not found': 'Букет не найден.',
};

export function fieldMessage(message) {
  if (['must not be blank', 'must not be null', 'не должно быть пустым', 'не должно равняться null'].includes(message)) {
    return 'Заполните поле.';
  }
  if (['must be a well-formed email address', 'должно иметь формат адреса электронной почты'].includes(message)) {
    return 'Введите корректный email.';
  }
  const size = /^(?:size must be between 0 and|размер должен находиться в диапазоне от 0 до) (\d+)$/.exec(message);
  return size ? `Допустимая длина — до ${size[1]} символов.` : 'Проверьте значение поля.';
}

export function normalizeApiError(error, body = error.response?.data) {
  const { response } = error;
  const status = response?.status;
  const code = body?.code;
  const message = (Object.hasOwn(ruleMessages, body?.message) && ruleMessages[body.message]) ||
    (Object.hasOwn(messages, code) && messages[code]) || (
    status === 413 ? 'Файл превышает допустимый размер 5 МиБ.' :
    !response || status >= 500
      ? 'Сервер недоступен. Повторите попытку позже.'
      : 'Не удалось выполнить запрос. Проверьте данные и повторите попытку.'
  );

  const fieldErrors = Object.fromEntries(
    Object.entries(body?.fieldErrors ?? {}).map(([field, detail]) => [field, fieldMessage(detail)]),
  );
  if (code === 'EMAIL_ALREADY_EXISTS') fieldErrors.email = message;

  return Object.assign(new Error(message), {
    status,
    code,
    fieldErrors,
    correlationId: body?.correlationId || response?.headers?.['x-correlation-id'],
  });
}
