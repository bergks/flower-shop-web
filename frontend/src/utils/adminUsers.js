export const temporaryPasswordHint = 'Не менее 12 символов, не только пробелы, до 72 байт UTF-8.';

export function temporaryPasswordError(password) {
  return !password.trim() || Array.from(password).length < 12 || new TextEncoder().encode(password).length > 72
    ? 'Пароль не соответствует требованиям.'
    : null;
}

export function userUpdateRevokesSessions(previous, next) {
  return previous.email !== next.email || previous.active !== next.active ||
    previous.roles.length !== next.roles.length || previous.roles.some((role) => !next.roles.includes(role));
}
