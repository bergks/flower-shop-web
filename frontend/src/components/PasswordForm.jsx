import { useState } from 'react';
import { useAuth } from '../hooks/useAuth.js';
import { Feedback } from './Feedback.jsx';
import { FormField } from './FormField.jsx';

const policy = 'Не менее 12 символов и не более 72 байт UTF-8. Пароль должен отличаться от текущего.';

export function PasswordForm({ children, disabled, temporary = false }) {
  const { changePassword } = useAuth();
  const [error, setError] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  async function submit(event) {
    event.preventDefault();
    const fields = new FormData(event.currentTarget);
    const currentPassword = fields.get('currentPassword');
    const newPassword = fields.get('newPassword');
    const confirmation = fields.get('confirmation');
    const fieldErrors = {};

    if (!currentPassword) {
      fieldErrors.currentPassword = 'Введите текущий пароль.';
    }
    if (Array.from(newPassword).length < 12 || new TextEncoder().encode(newPassword).length > 72) {
      fieldErrors.newPassword = 'Пароль не соответствует требованиям.';
    } else if (currentPassword === newPassword) {
      fieldErrors.newPassword = 'Выберите другой пароль.';
    }
    if (!confirmation || confirmation !== newPassword) {
      fieldErrors.confirmation = 'Повторите новый пароль.';
    }
    if (Object.keys(fieldErrors).length) {
      setError({ message: 'Проверьте выделенные поля.', fieldErrors });
      return;
    }

    setError(null);
    setSubmitting(true);
    try {
      await changePassword(currentPassword, newPassword);
    } catch (failure) {
      if (failure.code === 'INVALID_CREDENTIALS') {
        const message = 'Проверьте текущий пароль.';
        setError({ message, correlationId: failure.correlationId, fieldErrors: { currentPassword: message } });
      } else if (failure.code === 'PASSWORD_POLICY' || failure.code === 'PASSWORD_UNCHANGED') {
        const { message, correlationId } = failure;
        setError({ message, correlationId, fieldErrors: { newPassword: message } });
      } else {
        setError(failure);
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <form noValidate onSubmit={submit} onChange={() => setError(null)} aria-busy={submitting}>
      <Feedback error={error} />
      <fieldset className="form-fields" disabled={submitting || disabled}>
        <FormField
          label={temporary ? 'Временный пароль' : 'Текущий пароль'} name="currentPassword" type="password"
          autoComplete="current-password" required error={error?.fieldErrors?.currentPassword}
        />
        <FormField
          label="Новый пароль" name="newPassword" type="password" autoComplete="new-password" required
          hint={policy} error={error?.fieldErrors?.newPassword}
        />
        <FormField
          label="Подтверждение пароля" name="confirmation" type="password" autoComplete="new-password" required
          error={error?.fieldErrors?.confirmation}
        />
        <button className="button button--primary" type="submit">
          {submitting ? 'Сохранение…' : 'Сменить пароль'}
        </button>
        <div className="auth-card__footer">{children}</div>
      </fieldset>
    </form>
  );
}
