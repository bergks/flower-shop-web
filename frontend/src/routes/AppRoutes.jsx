import { Navigate, Outlet, Route, Routes } from 'react-router';
import { Feedback } from '../components/Feedback.jsx';
import { useAuth } from '../hooks/useAuth.js';
import { AppLayout } from '../layouts/AppLayout.jsx';
import { AuthLayout } from '../layouts/AuthLayout.jsx';
import { ChangePasswordPage } from '../pages/ChangePasswordPage.jsx';
import { LoginPage } from '../pages/LoginPage.jsx';
import { PlaceholderPage } from '../pages/PlaceholderPage.jsx';
import { ProfilePage } from '../pages/ProfilePage.jsx';
import { AccessDeniedPage, NotFoundPage } from '../pages/StatusPages.jsx';

function RequireSession({ allowTemporary = false }) {
  const { user } = useAuth();
  if (!user) {
    return <Navigate to="/login" replace />;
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
        <Navigate to={user.mustChangePassword ? '/change-password' : '/orders'} replace />
      ) : <LoginPage />} />
      <Route element={<RequireSession allowTemporary />}>
        <Route path="/change-password" element={<ChangePasswordPage />} />
      </Route>
      <Route element={<RequireSession />}>
        <Route index element={<Navigate to="/orders" replace />} />
        <Route element={<AppLayout />}>
          <Route path="/orders" element={<PlaceholderPage title="Заказы" />} />
          <Route element={<RequireRole roles={['MANAGER', 'ADMIN']} />}>
            <Route path="/orders/new" element={<PlaceholderPage title="Новый заказ" />} />
          </Route>
          <Route path="/orders/:id" element={<PlaceholderPage title="Карточка заказа" />} />
          <Route path="/customers" element={<PlaceholderPage title="Клиенты" />} />
          <Route path="/bouquets" element={<PlaceholderPage title="Букеты" />} />
          <Route path="/analytics" element={<PlaceholderPage title="Аналитика" />} />
          <Route element={<RequireRole roles={['ADMIN']} />}>
            <Route path="/admin/users" element={<PlaceholderPage title="Пользователи" />} />
            <Route path="/admin/audit" element={<PlaceholderPage title="Журнал аудита" />} />
          </Route>
          <Route path="/profile" element={<ProfilePage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
  );
}
