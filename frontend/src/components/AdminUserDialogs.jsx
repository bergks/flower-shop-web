import { useCallback, useState } from 'react';
import { getUser, resetUserPassword, saveUser } from '../api/admin.js';
import { useResource } from '../hooks/useResource.js';
import { useSubmission } from '../hooks/useSubmission.js';
import { temporaryPasswordError, temporaryPasswordHint } from '../utils/adminUsers.js';
import { roleNames } from '../utils/roles.js';
import { Feedback } from './Feedback.jsx';
import { FormField } from './FormField.jsx';
import { FormActions, LoadState, Modal } from './WorkControls.jsx';

function UserFields({ user, self, error }) {
  const fields = error?.fieldErrors;
  return <>
    <FormField name="fullName" label="Имя" defaultValue={user?.fullName} required maxLength={150} error={fields?.fullName} />
    <FormField name="email" label="Email" type="email" defaultValue={user?.email} required maxLength={150} error={fields?.email} />
    <fieldset className="form-fields admin-roles" aria-invalid={Boolean(fields?.roles)}>
      <legend>Роли</legend>
      {Object.entries(roleNames).map(([role, label]) => <label key={role} className="work-check">
        <input type="checkbox" name="role" value={role} defaultChecked={user?.roles.includes(role) ?? role === 'VIEWER'}
          disabled={self && role === 'ADMIN'} />{label}
      </label>)}
      {fields?.roles && <p className="field__error">{fields.roles}</p>}
    </fieldset>
    {user ? <label className="work-check">
      <input type="checkbox" name="active" defaultChecked={user.active} disabled={self} />Учётная запись активна
    </label> : <FormField name="temporaryPassword" label="Временный пароль" type="password" autoComplete="new-password"
      hint={temporaryPasswordHint} error={fields?.temporaryPassword} required />}
    {self && <p className="muted">При изменении своего email или набора ролей потребуется войти снова.</p>}
  </>;
}

function UserForm({ user, self, onClose, onDone, saving }) {
  const [validation, setValidation] = useState(null);
  const { pending, error, submit, clearError } = saving;
  const feedback = validation ?? error;

  function handleSubmit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const fields = new FormData(form);
    const fullName = fields.get('fullName').trim();
    const email = fields.get('email').trim();
    const roles = fields.getAll('role');
    const temporaryPassword = fields.get('temporaryPassword');
    if (self) roles.push('ADMIN');
    const fieldErrors = {};
    if (!fullName) fieldErrors.fullName = 'Введите имя.';
    if (!email || form.elements.email.validity.typeMismatch) fieldErrors.email = 'Введите корректный email.';
    if (!roles.length) fieldErrors.roles = 'Выберите хотя бы одну роль.';
    if (!user) {
      const passwordError = temporaryPasswordError(temporaryPassword);
      if (passwordError) fieldErrors.temporaryPassword = passwordError;
    }
    if (Object.keys(fieldErrors).length) {
      setValidation({ message: 'Проверьте выделенные поля.', fieldErrors });
      return;
    }

    const body = user
      ? { fullName, email, roles, active: self || fields.has('active') }
      : { fullName, email, roles, temporaryPassword };
    void submit(() => saveUser(user?.id, body), (updated) => onDone(user, updated));
  }

  return <form className="work-stack" noValidate onSubmit={handleSubmit} aria-busy={pending}
    onChange={() => { setValidation(null); clearError(); }}>
    <Feedback error={feedback} />
    <fieldset className="form-fields" disabled={pending}>
      <UserFields user={user} self={self} error={feedback} />
      <FormActions onCancel={onClose} pending={pending} label={user ? 'Сохранить' : 'Создать пользователя'} />
    </fieldset>
  </form>;
}

export function AdminUserDialog({ id, currentUserId, onClose, onDone }) {
  const load = useCallback((signal) => id ? getUser(id, signal) : Promise.resolve(null), [id]);
  const resource = useResource(load);
  const saving = useSubmission();
  return <Modal title={id ? 'Редактирование пользователя' : 'Новый пользователь'} onClose={onClose} pending={saving.pending}>
    {id && <LoadState resource={resource} />}
    {(!id || resource.data) && <UserForm user={resource.data} self={id === currentUserId}
      onClose={onClose} onDone={onDone} saving={saving} />}
    {id && !resource.data && <button className="button button--secondary" type="button" onClick={onClose}>Закрыть</button>}
  </Modal>;
}

export function AdminResetDialog({ user, onClose, onDone }) {
  const [validation, setValidation] = useState(null);
  const { pending, error, submit, clearError } = useSubmission();
  const feedback = validation ?? error;

  function handleSubmit(event) {
    event.preventDefault();
    const fields = new FormData(event.currentTarget);
    const temporaryPassword = fields.get('temporaryPassword');
    const passwordError = temporaryPasswordError(temporaryPassword);
    const confirmationError = temporaryPassword !== fields.get('confirmation') ? 'Пароли должны совпадать.' : null;
    if (passwordError || confirmationError) {
      setValidation({ message: 'Проверьте выделенные поля.', fieldErrors: { temporaryPassword: passwordError, confirmation: confirmationError } });
      return;
    }
    void submit(() => resetUserPassword(user.id, temporaryPassword), () => onDone(user));
  }

  return <Modal title="Сброс пароля" onClose={onClose} pending={pending}>
    <form className="work-stack" noValidate onSubmit={handleSubmit} aria-busy={pending}
      onChange={() => { setValidation(null); clearError(); }}>
      <p className="work-text">{user.fullName} · {user.email}</p>
      <p>Все сессии пользователя будут отозваны. При следующем входе потребуется сменить временный пароль.</p>
      <Feedback error={feedback} />
      <fieldset className="form-fields" disabled={pending}>
        <FormField name="temporaryPassword" label="Новый временный пароль" type="password" autoComplete="new-password" required
          hint={temporaryPasswordHint} error={feedback?.fieldErrors?.temporaryPassword} />
        <FormField name="confirmation" label="Подтверждение пароля" type="password" autoComplete="new-password" required
          error={feedback?.fieldErrors?.confirmation} />
        <FormActions onCancel={onClose} pending={pending} label="Сбросить пароль" />
      </fieldset>
    </form>
  </Modal>;
}
