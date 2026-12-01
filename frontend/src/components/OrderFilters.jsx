import { useEffect, useRef, useState } from 'react';
import { listCustomers } from '../api/customers.js';
import { listBouquets } from '../api/bouquets.js';
import { useResource } from '../hooks/useResource.js';
import { extraFilters, priceOperators, sortOptions } from '../utils/orderQuery.js';
import { categories, statuses } from '../utils/orders.js';
import { FormField } from './FormField.jsx';
import { Feedback } from './Feedback.jsx';
import { LoadState } from './WorkControls.jsx';

export function SelectOptions({ options }) {
  return Object.entries(options).map(([value, name]) => <option key={value} value={value}>{name}</option>);
}

function Search({ value, onSearch, disabled }) {
  const [draft, setDraft] = useState(value);
  const timer = useRef();
  useEffect(() => {
    setDraft(value);
    return () => clearTimeout(timer.current);
  }, [value, disabled]);

  return <FormField label="Поиск" type="search" value={draft} placeholder="Номер, клиент, букет или сумма"
    onChange={(event) => {
      const next = event.target.value;
      setDraft(next);
      clearTimeout(timer.current);
      timer.current = setTimeout(() => onSearch(next.trim()), 350);
    }} />;
}

function AdvancedFilters({ query, apply, error }) {
  const customers = useResource(listCustomers);
  const bouquets = useResource(listBouquets);
  const [fields, setFields] = useState(() => Object.fromEntries(extraFilters.map((key) => [key, query[key] ?? ''])));
  const [formError, setFormError] = useState(null);
  function field(key) {
    return {
      value: fields[key],
      onChange: (event) => setFields((previous) => ({
        ...previous,
        [key]: event.target.value,
        ...(key === 'priceOperator' && !event.target.value && { priceValue: '' }),
      })),
      error: error?.fieldErrors?.[key],
    };
  }

  return <form className="work-stack" onSubmit={(event) => {
    event.preventDefault();
    if (fields.dateFrom && fields.dateTo && fields.dateFrom > fields.dateTo) {
      setFormError({ message: 'Дата начала должна быть не позже даты окончания.' });
      return;
    }
    setFormError(null);
    apply(fields);
  }}>
    <LoadState resource={customers} loadingText="Загрузка клиентов…" />
    <LoadState resource={bouquets} loadingText="Загрузка букетов…" />
    <Feedback error={formError} />
    <div className="work-grid">
      <FormField as="select" label="Клиент" {...field('customerId')} disabled={!customers.data}>
        <option value="">Все клиенты</option>
        {customers.data?.map(({ id, fullName, active }) => <option key={id} value={id}>{fullName}{!active && ' (неактивен)'}</option>)}
      </FormField>
      <FormField as="select" label="Букет" {...field('bouquetId')} disabled={!bouquets.data}>
        <option value="">Все букеты</option>
        {bouquets.data?.map(({ id, name, active }) => <option key={id} value={id}>{name}{!active && ' (неактивен)'}</option>)}
      </FormField>
      <FormField as="select" label="Ценовая категория" {...field('amountCategory')}>
        <option value="">Все категории</option><SelectOptions options={categories} />
      </FormField>
      <FormField label="Тег" maxLength={50} {...field('tag')} />
      <FormField as="select" label="Сравнение суммы" {...field('priceOperator')}>
        <option value="">Любая сумма</option><SelectOptions options={priceOperators} />
      </FormField>
      <FormField type="number" label="Сумма, ₽" min="0" max="99999999.99" step="0.01"
        required={Boolean(fields.priceOperator)} disabled={!fields.priceOperator} {...field('priceValue')} />
      <FormField type="date" label="Дата заказа от" {...field('dateFrom')} />
      <FormField type="date" label="Дата заказа до" {...field('dateTo')} />
    </div>
    <div><button className="button button--primary">Применить фильтры</button></div>
  </form>;
}

export function OrderFilters({ query, change, clear, disabled, error }) {
  const [open, setOpen] = useState(() => extraFilters.some((key) => query[key]));
  const [reset, setReset] = useState(0);
  const extraKey = JSON.stringify(extraFilters.map((key) => query[key]));
  const searchHandler = useRef(change);
  searchHandler.current = change;

  return <div className="work-panel card work-stack">
    <fieldset className="form-fields" disabled={disabled}>
      <div className="work-grid">
        <Search key={reset} value={query.search ?? ''} disabled={disabled}
          onSearch={(search) => searchHandler.current({ search }, true)} />
        <FormField as="select" label="Статус" value={query.status ?? ''} error={error?.fieldErrors?.status}
          onChange={(event) => change({ status: event.target.value })}>
          <option value="">Все статусы</option><SelectOptions options={statuses} />
        </FormField>
        <FormField as="select" label="Оплата" value={query.paid ?? ''} onChange={(event) => change({ paid: event.target.value })}>
          <option value="">Любая</option><option value="true">Оплачен</option><option value="false">Не оплачен</option>
        </FormField>
        <FormField as="select" label="Сортировка" value={query.sort} onChange={(event) => change({ sort: event.target.value })}>
          <SelectOptions options={sortOptions} />
        </FormField>
      </div>
      <div className="work-actions">
        <button className="button button--secondary" type="button" aria-expanded={open} onClick={() => setOpen(!open)}>
          {open ? 'Скрыть дополнительные фильтры' : 'Дополнительные фильтры'}
        </button>
        <button className="button button--quiet" type="button" onClick={() => { setReset(reset + 1); clear(); }}>Сбросить фильтры</button>
      </div>
      {open && <AdvancedFilters key={`${reset}:${extraKey}`} query={query} apply={change} error={error} />}
    </fieldset>
  </div>;
}
