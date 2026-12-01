import { useState } from 'react';
import { listBouquets, saveBouquet, setBouquetActive } from '../api/bouquets.js';
import { listCustomers, saveCustomer, setCustomerActive } from '../api/customers.js';
import { Feedback } from '../components/Feedback.jsx';
import { FormField } from '../components/FormField.jsx';
import { FormActions, LoadState, Modal } from '../components/WorkControls.jsx';
import { useAuth } from '../hooks/useAuth.js';
import { useResource } from '../hooks/useResource.js';
import { useSubmission } from '../hooks/useSubmission.js';
import { formatMoney } from '../utils/format.js';
import { isAdmin } from '../utils/orders.js';

const customerCatalog = {
  title: 'Клиенты',
  create: 'Добавить клиента',
  edit: 'Редактировать клиента',
  load: listCustomers,
  save: saveCustomer,
  setActive: setCustomerActive,
  columns: [
    { key: 'fullName', label: 'Имя' },
    { key: 'phone', label: 'Телефон' },
    { key: 'email', label: 'Email' },
  ],
};

const bouquetCatalog = {
  title: 'Букеты',
  create: 'Добавить букет',
  edit: 'Редактировать букет',
  load: listBouquets,
  save: saveBouquet,
  setActive: setBouquetActive,
  columns: [
    { key: 'name', label: 'Название' },
    { key: 'description', label: 'Описание' },
    { key: 'price', label: 'Стоимость', format: formatMoney },
  ],
};

function CatalogDialog({ catalog, record, mode, onClose, onDone }) {
  const isCustomer = catalog === customerCatalog;
  const [values, setValues] = useState(() => Object.fromEntries(catalog.columns.map(({ key }) => [key, record?.[key] ?? ''])));
  const { pending, error, submit } = useSubmission();
  const activate = mode === 'activity';
  const activityLabel = record?.active ? 'Деактивировать' : 'Активировать';
  const title = activate ? activityLabel : record ? catalog.edit : catalog.create;
  const emailConflict = isCustomer && !activate && error?.status === 409;
  const displayError = emailConflict ? { ...error, message: 'Клиент с таким email уже существует.' } : error;
  const field = (key) => ({
    value: values[key],
    error: key === 'email' && emailConflict ? displayError.message : error?.fieldErrors?.[key],
    onChange: (event) => setValues((previous) => ({ ...previous, [key]: event.target.value })),
  });

  return <Modal title={title} onClose={onClose} pending={pending}>
    <form className="work-stack" onSubmit={(event) => {
      event.preventDefault();
      submit(
        () => activate ? catalog.setActive(record.id, !record.active) : catalog.save(record?.id, values),
        onDone,
      );
    }}>
      <Feedback error={displayError} />
      {activate ? <p>{activityLabel} запись «{record.fullName ?? record.name}»?</p> : (
        <fieldset className="form-fields" disabled={pending}>
          {isCustomer ? <>
            <FormField label="Имя" required maxLength={150} {...field('fullName')} />
            <FormField label="Телефон" type="tel" required minLength={10} maxLength={30}
              hint="От 10 до 15 цифр. Можно использовать +, скобки, дефис и пробелы." {...field('phone')} />
            <FormField label="Email" type="email" required maxLength={150} {...field('email')} />
          </> : <>
            <FormField label="Название" required maxLength={150} {...field('name')} />
            <FormField as="textarea" label="Описание" maxLength={1000} rows={4} {...field('description')} />
            <FormField label="Стоимость, ₽" type="number" required min="0.01" max="99999999.99" step="0.01" {...field('price')} />
          </>}
        </fieldset>
      )}
      <FormActions onCancel={onClose} pending={pending} label={activate ? activityLabel : 'Сохранить'} />
    </form>
  </Modal>;
}

function CatalogPage({ catalog }) {
  const { user } = useAuth();
  const admin = isAdmin(user);
  const resource = useResource(catalog.load);
  const [activity, setActivity] = useState('all');
  const [dialog, setDialog] = useState(null);
  const records = resource.data?.filter((item) => activity === 'all' || item.active === (activity === 'active'))
    .sort((a, b) => Number(b.active) - Number(a.active) ||
      (a.fullName ?? a.name).localeCompare(b.fullName ?? b.name, 'ru'));

  return <div className="work-stack">
    <header className="work-header">
      <h1>{catalog.title}</h1>
      {admin && <button className="button button--primary" type="button" onClick={() => setDialog({ mode: 'create' })}>{catalog.create}</button>}
    </header>
    <div className="work-actions work-list-tools">
      <FormField as="select" label="Активность" value={activity} onChange={(event) => setActivity(event.target.value)}>
        <option value="all">Все записи</option><option value="active">Активные</option><option value="inactive">Неактивные</option>
      </FormField>
      <button className="button button--secondary" type="button" disabled={resource.loading} onClick={resource.reload}>Обновить список</button>
    </div>
    <LoadState resource={resource} />
    {records?.length === 0 && <p className="empty-state card">Записи не найдены.</p>}
    {records?.length > 0 && <div className="table-scroll card" role="region" aria-label={catalog.title} tabIndex={0}>
      <table className="table catalog-table">
        <thead><tr>
          {catalog.columns.map(({ key, label }) => <th scope="col" key={key}>{label}</th>)}
          <th scope="col">Активность</th>
          {admin && <th scope="col">Действия</th>}
        </tr></thead>
        <tbody>{records.map((record) => <tr key={record.id}>
          {catalog.columns.map(({ key, format }) => <td key={key} className={key === 'price' ? 'keep-line' : 'work-text'}>
            {format ? format(record[key]) : record[key] || '—'}
          </td>)}
          <td><span className={`badge${record.active ? '' : ' badge--neutral'}`}>{record.active ? 'Активна' : 'Неактивна'}</span></td>
          {admin && <td><div className="work-actions catalog-actions">
            <button type="button" className="text-button" onClick={() => setDialog({ mode: 'edit', record })}>Редактировать</button>
            <button type="button" className="text-button"
              onClick={() => setDialog({ mode: 'activity', record })}>{record.active ? 'Деактивировать' : 'Активировать'}</button>
          </div></td>}
        </tr>)}</tbody>
      </table>
    </div>}
    {admin && dialog && <CatalogDialog catalog={catalog} {...dialog} onClose={() => setDialog(null)} onDone={() => {
      setDialog(null);
      resource.reload();
    }} />}
  </div>;
}

export function CustomersPage() {
  return <CatalogPage catalog={customerCatalog} />;
}

export function BouquetsPage() {
  return <CatalogPage catalog={bouquetCatalog} />;
}
