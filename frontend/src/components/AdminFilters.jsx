import { FormField } from './FormField.jsx';

export function AdminListOptions({ query, sorts }) {
  const sizes = [...new Set([10, 20, 50, 100, query.size])].sort((a, b) => a - b);
  return <>
    <FormField as="select" name="sort" label="Сортировка" defaultValue={query.sort}>
      {Object.entries(sorts).map(([value, name]) => <option value={value} key={value}>{name}</option>)}
    </FormField>
    <FormField as="select" name="size" label="Записей на странице" defaultValue={query.size}>
      {sizes.map((size) => <option key={size} value={size}>{size}</option>)}
    </FormField>
  </>;
}

export function AdminFilterActions({ onReset }) {
  return <div className="work-actions">
    <button className="button button--primary">Применить фильтры</button>
    <button className="button button--secondary" type="button" onClick={onReset}>Сбросить фильтры</button>
  </div>;
}
