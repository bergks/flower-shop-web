import { useEffect, useId, useRef } from 'react';
import { Feedback } from './Feedback.jsx';

export function LoadState({ resource, loadingText = 'Загрузка данных…' }) {
  if (resource.loading) return <p className="work-panel card muted" role="status">{loadingText}</p>;
  if (!resource.error) return null;
  return <div className="work-panel card">
    <Feedback error={resource.error} />
    <button className="button button--secondary" type="button" onClick={resource.reload}>Повторить загрузку</button>
  </div>;
}

export function Modal({ title, children, onClose, pending, wide = false }) {
  const dialog = useRef(null);
  const titleId = useId();
  useEffect(() => {
    const element = dialog.current;
    element.showModal();
    return () => element.close();
  }, []);

  return <dialog ref={dialog} className={wide ? 'modal modal--wide' : 'modal'} aria-labelledby={titleId} onCancel={(event) => {
    event.preventDefault();
    if (!pending) onClose();
  }}>
    <h2 id={titleId}>{title}</h2>
    {children}
  </dialog>;
}

export function FormActions({ onCancel, pending, label = 'Сохранить', disabled }) {
  return <div className="work-actions">
    <button className="button button--primary" disabled={pending || disabled}>{pending ? 'Отправка…' : label}</button>
    {onCancel && <button className="button button--secondary" type="button" disabled={pending} onClick={onCancel}>Отмена</button>}
  </div>;
}

export function Pagination({ page, totalPages, totalElements, onPage, records = 'заказов' }) {
  return <div className="work-actions work-pagination" aria-label={`Страницы ${records}`}>
    <span role="status">Всего {records} {totalElements}{totalPages > 0 && ` · Страница ${page + 1} из ${totalPages}`}</span>
    <div className="work-actions">
      <button className="button button--secondary" type="button" disabled={page === 0} onClick={() => onPage(page - 1)}>Назад</button>
      <button className="button button--secondary" type="button" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)}>Далее</button>
    </div>
  </div>;
}
