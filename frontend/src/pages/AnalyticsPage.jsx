import {
  Bar, BarChart, CartesianGrid, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts';
import { getAnalytics } from '../api/analytics.js';
import { LoadState } from '../components/WorkControls.jsx';
import { useResource } from '../hooks/useResource.js';
import { formatMoney } from '../utils/format.js';
import { categories, statuses } from '../utils/orders.js';

const number = new Intl.NumberFormat('ru-RU');
const percent = new Intl.NumberFormat('ru-RU', { style: 'unit', unit: 'percent', maximumFractionDigits: 2 });
const display = (value, format = number.format) => value == null ? '—' : format(value);
const statusColors = {
  NEW: 'var(--color-control-border)',
  CONFIRMED: 'var(--color-accent)',
  IN_DELIVERY: '#a9844f',
  DELIVERED: 'var(--color-accent-hover)',
  CANCELLED: 'var(--color-error)',
};
const tick = { fill: 'var(--color-text)', fontSize: 12 };
const tooltipStyle = { color: 'var(--color-text)', whiteSpace: 'normal', maxWidth: '15rem' };
const shortName = (name) => name.length > 14 ? `${name.slice(0, 13)}…` : name;

function Distribution({ title, children, data }) {
  return <section className="card work-panel work-stack">
    <h2>{title}</h2>
    {data.some(({ count }) => count > 0) ? children : <p className="muted">Нет заказов для отображения.</p>}
  </section>;
}

function RelatedTable({ data, label }) {
  return <div className="table-scroll" tabIndex={0} role="region" aria-label={`Заказы по ${label}`}>
    <table className="table">
      <thead><tr><th scope="col">Название</th><th scope="col">Заказы</th></tr></thead>
      <tbody>{data.map(({ id, name, count }) => <tr key={id}><td className="work-text">{name}</td><td>{number.format(count)}</td></tr>)}</tbody>
    </table>
  </div>;
}

export function AnalyticsSummary({ summary }) {
  if (!summary?.metrics) return <p className="empty-state card">Нет данных для аналитики.</p>;
  const { metrics, mostPopularBouquet } = summary;
  const byStatus = (summary.byStatus ?? []).map(({ status, count }) => ({
    status, count, name: statuses[status] ?? status, fill: statusColors[status] ?? 'var(--color-accent)',
  }));
  const byCategory = (summary.byAmountCategory ?? []).map(({ category, count }) => ({ name: categories[category] ?? category, count }));
  const byBouquet = summary.byBouquet ?? [];
  const byCustomer = summary.byCustomer ?? [];
  const bouquetChart = byBouquet.slice(0, 10);
  const mainMetrics = [
    ['Всего заказов', display(metrics.totalOrders)],
    ['Заказы вне архива', display(metrics.nonArchivedOrders)],
    ['Архивные заказы', display(metrics.archivedOrders)],
    ['Оплаченные заказы', display(metrics.paidOrders)],
    ['Выручка по доставленным заказам', display(metrics.deliveredRevenue, formatMoney)],
    ['Средняя стоимость заказа', display(metrics.averageOrderPrice, formatMoney)],
  ];
  const extraMetrics = [
    ['Клиенты', display(metrics.totalCustomers)],
    ['Букеты', display(metrics.totalBouquets)],
    ['Минимальная стоимость заказа', display(metrics.minOrderPrice, formatMoney)],
    ['Максимальная стоимость заказа', display(metrics.maxOrderPrice, formatMoney)],
    ['Доля отменённых заказов', display(metrics.cancellationRatePercent, percent.format)],
    ['Самый популярный букет', mostPopularBouquet ? `${mostPopularBouquet.name} · ${number.format(mostPopularBouquet.count)}` : '—'],
  ];

  return <>
    <dl className="work-grid work-data analytics-metrics" aria-label="Основные показатели">
      {mainMetrics.map(([label, value]) => <div key={label} className="card work-panel"><dt>{label}</dt><dd>{value}</dd></div>)}
    </dl>
    <section className="card work-panel work-stack">
      <h2>Дополнительные показатели</h2>
      <dl className="work-grid work-data">{extraMetrics.map(([label, value]) => (
        <div key={label}><dt>{label}</dt><dd>{value}</dd></div>
      ))}</dl>
    </section>
    {metrics.totalOrders === 0 && <p className="empty-state card">Заказов пока нет.</p>}
    <div className="analytics-charts">
      <Distribution title="Заказы по статусам" data={byStatus}>
        <div className="analytics-chart">
          <ResponsiveContainer width="100%" height="100%">
            <PieChart>
              <Pie data={byStatus} dataKey="count" nameKey="name" innerRadius="50%" outerRadius="84%" isAnimationActive={false} />
              <Tooltip formatter={(value) => number.format(value)} contentStyle={tooltipStyle} />
            </PieChart>
          </ResponsiveContainer>
        </div>
        <ul className="chart-legend">
          {byStatus.map(({ status, name, fill, count }) => <li key={status}>
            <span aria-hidden="true" style={{ backgroundColor: fill }} />{name} · {number.format(count)}
          </li>)}
        </ul>
      </Distribution>
      <Distribution title="Заказы по ценовым категориям" data={byCategory}>
        <div className="analytics-chart">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={byCategory}>
              <CartesianGrid vertical={false} stroke="var(--color-border)" />
              <XAxis dataKey="name" tick={tick} />
              <YAxis allowDecimals={false} width={34} tick={tick} />
              <Tooltip formatter={(value) => number.format(value)} contentStyle={tooltipStyle} />
              <Bar dataKey="count" name="Заказы" fill="var(--color-accent)" isAnimationActive={false} />
            </BarChart>
          </ResponsiveContainer>
        </div>
      </Distribution>
      <Distribution title="Заказы по букетам" data={byBouquet}>
        <div className="analytics-chart" style={{ height: Math.max(140, bouquetChart.length * 28 + 44) }}>
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={bouquetChart} layout="vertical">
              <CartesianGrid horizontal={false} stroke="var(--color-border)" />
              <XAxis type="number" allowDecimals={false} tick={tick} />
              <YAxis type="category" dataKey="name" width={104} tick={tick} tickFormatter={shortName} />
              <Tooltip formatter={(value) => number.format(value)} contentStyle={tooltipStyle} />
              <Bar dataKey="count" name="Заказы" fill="var(--color-accent)" isAnimationActive={false} />
            </BarChart>
          </ResponsiveContainer>
        </div>
        <details><summary>Таблица по всем букетам</summary><RelatedTable data={byBouquet} label="букетам" /></details>
      </Distribution>
      <Distribution title="Заказы по клиентам" data={byCustomer}>
        <RelatedTable data={byCustomer.slice(0, 10)} label="клиентам" />
        {byCustomer.length > 10 && <details><summary>Остальные клиенты</summary><RelatedTable data={byCustomer.slice(10)} label="остальным клиентам" /></details>}
      </Distribution>
    </div>
  </>;
}

export default function AnalyticsPage() {
  const resource = useResource(getAnalytics);
  return <div className="work-stack">
    <header className="work-header"><h1>Аналитика</h1></header>
    <LoadState resource={resource} />
    {!resource.loading && !resource.error && <AnalyticsSummary summary={resource.data} />}
  </div>;
}
