import { lazy, Suspense } from 'react';
import { Navigate, Outlet, Route, Routes, useSearchParams } from 'react-router';
import { Feedback } from '../components/Feedback.jsx';
import { useAuth } from '../hooks/useAuth.js';
import { AppLayout } from '../layouts/AppLayout.jsx';
import { AuthLayout } from '../layouts/AuthLayout.jsx';
import { AdminAuditPage } from '../pages/AdminAuditPage.jsx';
import { AdminUsersPage } from '../pages/AdminUsersPage.jsx';
import { BouquetsPage, CustomersPage } from '../pages/CatalogPage.jsx';
import { ChangePasswordPage } from '../pages/ChangePasswordPage.jsx';
import { LoginPage } from '../pages/LoginPage.jsx';
import { NewOrderPage } from '../pages/NewOrderPage.jsx';
import { OrderDetailPage } from '../pages/OrderDetailPage.jsx';
import { OrdersPage } from '../pages/OrdersPage.jsx';
import { ProfilePage } from '../pages/ProfilePage.jsx';
import { AccessDeniedPage, NotFoundPage } from '../pages/StatusPages.jsx';
import { SwaggerAccessPage } from '../pages/SwaggerAccessPage.jsx';

const AnalyticsPage = lazy(() => import('../pages/AnalyticsPage.jsx'));

function RequireSession({ allowTemporary = false }) {
  const { user } = useAuth();
  const [params] = useSearchParams();
  if (!user) {
    return <Navigate to={allowTemporary && params.get('swagger') === '1' ? '/login?swagger=1' : '/login'} replace />;
  }
  if (user.mustChangePassword && !allowTemporary) {
    return <Navigate to="/change-password" replace />;
  }
  return <Outlet />;
}

function RequireRole({ roles }) {
  const { user } = useAuth();
  return roles.some((role) => user.roles.includes(role)) ? <Outlet /> : <AccessDeniedPage />;
}

export function AppRoutes() {
  const { user, restoring, restoreError, restore } = useAuth();
  const [params] = useSearchParams();
  const swaggerLogin = params.get('swagger') === '1';

  if (restoring) {
    return <AuthLayout title="Проверка сессии"><p role="status" className="muted">Подождите немного…</p></AuthLayout>;
  }
  if (restoreError) {
    return (
      <AuthLayout title="Не удалось проверить сессию">
        <Feedback error={restoreError} />
        <button className="button button--primary" type="button" onClick={restore}>Повторить попытку</button>
      </AuthLayout>
    );
  }

  return (
    <Routes>
      <Route path="/login" element={user ? (
        <Navigate to={user.mustChangePassword
          ? `/change-password${swaggerLogin ? '?swagger=1' : ''}`
          : swaggerLogin ? '/admin/swagger' : '/orders'} replace />
      ) : <LoginPage />} />
      <Route element={<RequireSession allowTemporary />}>
        <Route path="/change-password" element={<ChangePasswordPage />} />
      </Route>
      <Route element={<RequireSession />}>
        <Route index element={<Navigate to="/orders" replace />} />
        <Route element={<AppLayout />}>
          <Route path="/orders" element={<OrdersPage />} />
          <Route element={<RequireRole roles={['MANAGER', 'ADMIN']} />}>
            <Route path="/orders/new" element={<NewOrderPage />} />
          </Route>
          <Route path="/orders/:id" element={<OrderDetailPage />} />
          <Route path="/customers" element={<CustomersPage />} />
          <Route path="/bouquets" element={<BouquetsPage />} />
          <Route path="/analytics" element={<Suspense fallback={<p className="work-panel card muted" role="status">Загрузка аналитики…</p>}>
            <AnalyticsPage />
          </Suspense>} />
          <Route element={<RequireRole roles={['ADMIN']} />}>
            <Route path="/admin/users" element={<AdminUsersPage />} />
            <Route path="/admin/audit" element={<AdminAuditPage />} />
            <Route path="/admin/swagger" element={<SwaggerAccessPage />} />
          </Route>
          <Route path="/profile" element={<ProfilePage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
  );
}
