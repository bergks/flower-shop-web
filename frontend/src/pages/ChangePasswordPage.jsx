import { useState } from 'react';
import { Link } from 'react-router';
import { Feedback } from '../components/Feedback.jsx';
import { PasswordForm } from '../components/PasswordForm.jsx';
import { useAuth } from '../hooks/useAuth.js';
import { AuthLayout } from '../layouts/AuthLayout.jsx';

export function ChangePasswordPage() {
  const { user, logout } = useAuth();
  const [error, setError] = useState(null);
  const [leaving, setLeaving] = useState(false);
  const temporary = user.mustChangePassword;

  async function signOut() {
    setError(null);
    setLeaving(true);
    try {
      await logout();
    } catch (failure) {
      setError(failure);
    } finally {
      setLeaving(false);
    }
  }

  return (
    <AuthLayout
      title={temporary ? 'Смена временного пароля' : 'Смена пароля'}
      description={temporary ? 'Для доступа к разделам смените временный пароль.' : 'После смены пароля войдите снова.'}
    >
      <Feedback error={error} />
      <PasswordForm temporary={temporary} disabled={leaving}>
        {temporary ? (
          <button className="text-button" type="button" onClick={signOut} disabled={leaving}>
            {leaving ? 'Выход…' : 'Выйти из системы'}
          </button>
        ) : <Link to="/profile">Вернуться в профиль</Link>}
      </PasswordForm>
    </AuthLayout>
  );
}
