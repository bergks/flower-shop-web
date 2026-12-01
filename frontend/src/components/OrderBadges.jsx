import { categories, statuses } from '../utils/orders.js';

export function StatusBadge({ status }) {
  return <span className={`badge order-status order-status--${status.toLowerCase()}`}>{statuses[status]}</span>;
}

export function CategoryBadge({ category }) {
  return <span className="badge badge--neutral">{categories[category]}</span>;
}
