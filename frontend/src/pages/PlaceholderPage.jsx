import { LayoutList } from 'lucide-react';

export function PlaceholderPage({ title }) {
  return (
    <>
      <h1 className="page-title">{title}</h1>
      <div className="card empty-state">
        <span className="empty-state__icon"><LayoutList size={23} aria-hidden="true" /></span>
        <p>Раздел в разработке</p>
      </div>
    </>
  );
}
