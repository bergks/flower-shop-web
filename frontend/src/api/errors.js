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
};

function fieldMessage(message) {
  if (['must not be blank', 'must not be null', 'не должно быть пустым', 'не должно равняться null'].includes(message)) {
    return 'Заполните поле.';
  }
  if (['must be a well-formed email address', 'должно иметь формат адреса электронной почты'].includes(message)) {
    return 'Введите корректный email.';
  }
  const size = /^(?:size must be between 0 and|размер должен находиться в диапазоне от 0 до) (\d+)$/.exec(message);
  return size ? `Допустимая длина — до ${size[1]} символов.` : 'Проверьте значение поля.';
}

export function normalizeApiError(error) {
  const { response } = error;
  const status = response?.status;
  const body = response?.data;
  const code = body?.code;
  const message = (Object.hasOwn(messages, code) && messages[code]) || (
    !response || status >= 500
      ? 'Сервер недоступен. Повторите попытку позже.'
      : 'Не удалось выполнить запрос. Проверьте данные и повторите попытку.'
  );

  return Object.assign(new Error(message), {
    status,
    code,
    fieldErrors: Object.fromEntries(
      Object.entries(body?.fieldErrors ?? {}).map(([field, detail]) => [field, fieldMessage(detail)]),
    ),
    correlationId: body?.correlationId || response?.headers?.['x-correlation-id'],
  });
}
