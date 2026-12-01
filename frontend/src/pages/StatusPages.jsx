import { FileQuestion, ShieldAlert } from 'lucide-react';
import { Link } from 'react-router';

export function AccessDeniedPage() {
  return (
    <section className="card empty-state">
      <span className="empty-state__icon"><ShieldAlert size={25} aria-hidden="true" /></span>
      <h1>Доступ ограничен</h1>
      <p className="muted">У вашей учётной записи нет доступа к этому разделу.</p>
      <Link to="/orders" className="button button--secondary">К заказам</Link>
    </section>
  );
}

export function NotFoundPage() {
  return (
    <section className="card empty-state">
      <span className="empty-state__icon"><FileQuestion size={25} aria-hidden="true" /></span>
      <h1>Страница не найдена</h1>
      <p className="muted">Проверьте адрес страницы.</p>
      <Link to="/" className="button button--secondary">На главную</Link>
    </section>
  );
}
