import { useState } from 'react';
import { Feedback } from '../components/Feedback.jsx';
import { FormField } from '../components/FormField.jsx';
import { useAuth } from '../hooks/useAuth.js';
import { AuthLayout } from '../layouts/AuthLayout.jsx';

export function LoginPage() {
  const { login, notice } = useAuth();
  const [error, setError] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const fields = new FormData(form);
    const email = fields.get('email').trim();
    const password = fields.get('password');
    const fieldErrors = {};
    if (!email || form.elements.email.validity.typeMismatch || email.length > 150) {
      fieldErrors.email = 'Введите корректный email (до 150 символов).';
    }
    if (!password) {
      fieldErrors.password = 'Введите пароль.';
    }
    if (Object.keys(fieldErrors).length) {
      setError({ message: 'Проверьте выделенные поля.', fieldErrors });
      return;
    }

    setError(null);
    setSubmitting(true);
    try {
      await login(email, password);
    } catch (failure) {
      setError(failure);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout title="Вход в систему" description="Войдите с рабочим email и паролем.">
      <Feedback error={error} message={notice} />
      <form noValidate onSubmit={submit} onChange={() => setError(null)} aria-busy={submitting}>
        <fieldset className="form-fields" disabled={submitting}>
          <FormField
            label="Рабочий email" name="email" type="email" autoComplete="username" required
            error={error?.fieldErrors?.email} placeholder="name@example.com"
          />
          <FormField
            label="Пароль" name="password" type="password" autoComplete="current-password" required
            error={error?.fieldErrors?.password}
          />
          <button className="button button--primary" type="submit">
            {submitting ? 'Вход…' : 'Войти'}
          </button>
        </fieldset>
      </form>
    </AuthLayout>
  );
}
