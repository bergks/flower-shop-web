import { useState } from 'react';
import { BarChart3, ClipboardList, Code2, Flower2, LogOut, Menu, ScrollText, Shield, UserRound, Users, X } from 'lucide-react';
import { NavLink, Outlet, useLocation } from 'react-router';
import { Brand } from '../components/Brand.jsx';
import { Feedback } from '../components/Feedback.jsx';
import { useAuth } from '../hooks/useAuth.js';

const sections = [
  { path: '/orders', label: 'Заказы', Icon: ClipboardList },
  { path: '/customers', label: 'Клиенты', Icon: Users },
  { path: '/bouquets', label: 'Букеты', Icon: Flower2 },
  { path: '/analytics', label: 'Аналитика', Icon: BarChart3 },
];

const adminSections = [
  { path: '/admin/swagger', label: 'Swagger API', Icon: Code2 },
  { path: '/admin/users', label: 'Пользователи', Icon: Shield },
  { path: '/admin/audit', label: 'Журнал аудита', Icon: ScrollText },
];

function NavItems({ items, onSelect }) {
  return (
    <ul className="navigation__list">
      {items.map(({ path, label, Icon }) => (
        <li key={path}>
          <NavLink to={path} className="navigation__link" onClick={onSelect}>
            <Icon size={19} aria-hidden="true" /> {label}
          </NavLink>
        </li>
      ))}
    </ul>
  );
}

export function AppLayout() {
  const { user, logout } = useAuth();
  const location = useLocation();
  const [openAtLocation, setOpenAtLocation] = useState(null);
  const [leaving, setLeaving] = useState(false);
  const [error, setError] = useState(null);
  const menuOpen = openAtLocation === location;
  const closeMenu = () => setOpenAtLocation(null);

  async function signOut() {
    setError(null);
    setLeaving(true);
    try {
      await logout();
    } catch (failure) {
      setError(failure);
    } finally {
      setLeaving(false);
    }
  }

  return (
    <div className="app-layout">
      <header className="topbar">
        <div className="topbar__leading">
          <button
            className="button button--icon topbar__menu" type="button" aria-label={menuOpen ? 'Закрыть меню' : 'Открыть меню'}
            aria-controls="sidebar" aria-expanded={menuOpen}
            onClick={() => setOpenAtLocation(menuOpen ? null : location)}
          >
            {menuOpen ? <X size={21} aria-hidden="true" /> : <Menu size={21} aria-hidden="true" />}
          </button>
          <div className="topbar__brand"><Brand /></div>
        </div>
        <div className="topbar__actions">
          <NavLink to="/profile" className="topbar__profile" aria-label={`Профиль — ${user.fullName}`} title="Профиль">
            <span className="topbar__avatar"><UserRound size={17} aria-hidden="true" /></span>
            <span className="topbar__name">{user.fullName}</span>
          </NavLink>
          <button
            type="button" className="button button--quiet topbar__logout" disabled={leaving} onClick={signOut}
            aria-label="Выйти из системы" title="Выйти из системы"
          >
            <LogOut size={18} aria-hidden="true" /> <span>{leaving ? 'Выход…' : 'Выйти'}</span>
          </button>
        </div>
      </header>
      <aside className={`sidebar${menuOpen ? ' sidebar--open' : ''}`} id="sidebar">
        <div className="sidebar__brand"><Brand /></div>
        <nav className="navigation" aria-label="Разделы приложения">
          <NavItems items={sections} onSelect={closeMenu} />
          {user.roles.includes('ADMIN') && (
            <div className="navigation__admin">
              <p className="navigation__label">Администрирование</p>
              <NavItems items={adminSections} onSelect={closeMenu} />
            </div>
          )}
        </nav>
      </aside>
      <main className="workspace">
        <Feedback error={error} />
        <Outlet />
      </main>
    </div>
  );
}
