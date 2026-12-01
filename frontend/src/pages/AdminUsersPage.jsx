import { useState } from 'react';
import { listUsers } from '../api/admin.js';
import { endRevokedSession } from '../api/client.js';
import { AdminFilterActions, AdminListOptions } from '../components/AdminFilters.jsx';
import { AdminResetDialog, AdminUserDialog } from '../components/AdminUserDialogs.jsx';
import { Feedback } from '../components/Feedback.jsx';
import { FormField } from '../components/FormField.jsx';
import { LoadState, Pagination } from '../components/WorkControls.jsx';
import { useAdminList } from '../hooks/useAdminList.js';
import { useAuth } from '../hooks/useAuth.js';
import { adminFilterParams, userQuery, userSort } from '../utils/adminQuery.js';
import { userUpdateRevokesSessions } from '../utils/adminUsers.js';
import { formatDateTime } from '../utils/format.js';
import { roleNames } from '../utils/roles.js';

function UserFilters({ query, apply, reset, error }) {
  return <form className="card work-panel work-stack" aria-label="Фильтры пользователей" onSubmit={(event) => {
    event.preventDefault();
    apply(adminFilterParams(new FormData(event.currentTarget)));
  }}>
    <div className="work-grid">
      <FormField label="Поиск по имени или email" name="search" type="search" defaultValue={query.search} error={error?.fieldErrors?.search} />
      <FormField as="select" label="Роль" name="role" defaultValue={query.role ?? ''}>
        <option value="">Все роли</option>
        {Object.entries(roleNames).map(([role, label]) => <option key={role} value={role}>{label}</option>)}
      </FormField>
      <FormField as="select" label="Активность" name="active" defaultValue={query.active == null ? '' : String(query.active)}>
        <option value="">Все пользователи</option><option value="true">Активные</option><option value="false">Неактивные</option>
      </FormField>
      <AdminListOptions query={query} sorts={userSort} />
    </div>
    <AdminFilterActions onReset={reset} />
  </form>;
}

function UsersTable({ users, edit, resetPassword }) {
  return <div className="table-scroll card" tabIndex={0} role="region" aria-label="Таблица пользователей">
    <table className="table admin-table">
      <thead><tr>
        <th scope="col">Имя</th><th scope="col">Email</th><th scope="col">Роли</th><th scope="col">Активность</th>
        <th scope="col">Смена пароля</th><th scope="col">Дата создания</th><th scope="col">Действия</th>
      </tr></thead>
      <tbody>{users.map((user) => <tr key={user.id}>
        <td className="work-text">{user.fullName}</td><td className="work-text">{user.email}</td>
        <td><div className="work-tags">{user.roles.map((role) => <span className="badge badge--neutral" key={role}>{roleNames[role] ?? role}</span>)}</div></td>
        <td><span className={user.active ? 'badge' : 'badge badge--neutral'}>{user.active ? 'Активна' : 'Неактивна'}</span></td>
        <td>{user.mustChangePassword ? 'Обязательна' : 'Не требуется'}</td>
        <td className="keep-line">{formatDateTime(user.createdAt)}</td>
        <td><div className="work-actions">
          <button type="button" className="text-button" onClick={() => edit(user)}>Редактировать</button>
          <button type="button" className="text-button" onClick={() => resetPassword(user)}>Сбросить пароль</button>
        </div></td>
      </tr>)}</tbody>
    </table>
  </div>;
}

export function AdminUsersPage() {
  const { user, loadCurrentUser } = useAuth();
  const { query, resource, result, filterKey, setFilters, changePage } = useAdminList(userQuery, listUsers);
  const [dialog, setDialog] = useState(null);
  const [notice, setNotice] = useState(null);
  const [profileError, setProfileError] = useState(null);
  const [formKey, setFormKey] = useState(0);

  function done(message) {
    setDialog(null);
    setNotice(message);
    resource.reload();
  }

  function saved(previous, updated) {
    if (previous?.id === user.id) {
      if (userUpdateRevokesSessions(previous, updated)) {
        endRevokedSession(user.id);
        return;
      }
      if (previous.fullName !== updated.fullName) void loadCurrentUser().catch(setProfileError);
    }
    done(previous ? 'Данные пользователя сохранены.' : 'Пользователь создан.');
  }

  function resetDone(target) {
    if (target.id === user.id) endRevokedSession(user.id);
    else done('Временный пароль установлен. Сессии пользователя отозваны.');
  }

  return <div className="work-stack">
    <header className="work-header"><h1>Пользователи</h1>
      <button className="button button--primary" type="button" onClick={() => setDialog({ type: 'create' })}>Новый пользователь</button>
    </header>
    <UserFilters key={`${filterKey}-${formKey}`} query={query} error={resource.error} apply={setFilters}
      reset={() => { setFilters({}); setFormKey((key) => key + 1); }} />
    <Feedback message={notice} />
    <Feedback error={profileError} />
    <LoadState resource={resource} />
    {result && <>
      {result.content.length ? <UsersTable users={result.content}
        edit={(target) => setDialog({ type: 'edit', target })}
        resetPassword={(target) => setDialog({ type: 'reset', target })} />
        : <p className="empty-state card">Пользователи не найдены.</p>}
      <Pagination {...result} onPage={changePage} records="пользователей" />
    </>}
    {dialog && (dialog.type === 'reset'
      ? <AdminResetDialog user={dialog.target} onClose={() => setDialog(null)} onDone={resetDone} />
      : <AdminUserDialog id={dialog.target?.id} currentUserId={user.id} onClose={() => setDialog(null)} onDone={saved} />)}
  </div>;
}
