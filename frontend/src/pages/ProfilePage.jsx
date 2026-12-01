import { useEffect, useState } from 'react';
import { KeyRound } from 'lucide-react';
import { Link } from 'react-router';
import { Feedback } from '../components/Feedback.jsx';
import { useAuth } from '../hooks/useAuth.js';
import { roleNames } from '../utils/roles.js';

export function ProfilePage() {
  const { user, loadCurrentUser } = useAuth();
  const [error, setError] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    loadCurrentUser(controller.signal).catch((failure) => {
      if (!controller.signal.aborted) {
        setError(failure);
      }
    });
    return () => controller.abort();
  }, [loadCurrentUser]);

  return (
    <>
      <h1 className="page-title">Профиль</h1>
      <Feedback error={error} />
      <section className="card profile-card" aria-label="Данные учётной записи">
        <dl className="profile-data">
          <div><dt>Имя</dt><dd>{user.fullName}</dd></div>
          <div><dt>Email</dt><dd>{user.email}</dd></div>
          <div>
            <dt>Роли</dt>
            <dd className="profile-roles">
              {user.roles.map((role) => <span className="badge" key={role}>{roleNames[role]}</span>)}
            </dd>
          </div>
        </dl>
        <Link to="/change-password" className="button button--secondary">
          <KeyRound size={17} aria-hidden="true" /> Сменить пароль
        </Link>
      </section>
    </>
  );
}
