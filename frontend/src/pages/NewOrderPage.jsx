import { Link, useLocation, useNavigate } from 'react-router';
import { OrderForm } from '../components/OrderForm.jsx';

export function NewOrderPage() {
  const navigate = useNavigate();
  const { state } = useLocation();
  const returnTo = state?.returnTo ?? '/orders';

  return <div className="work-stack">
    <div><Link to={returnTo}>К списку заказов</Link></div>
    <h1>Новый заказ</h1>
    <div className="card work-panel order-create">
      <OrderForm onSaved={(order) => navigate(`/orders/${order.id}`, { replace: true, state: { returnTo } })}
        onCancel={() => navigate(returnTo)} />
    </div>
  </div>;
}
