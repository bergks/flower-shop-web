import { Brand } from '../components/Brand.jsx';

export function AuthLayout({ title, description, children }) {
  return (
    <main className="auth-layout">
      <section className="card auth-card" aria-labelledby="auth-title">
        <Brand />
        <header className="auth-card__header">
          <h1 id="auth-title">{title}</h1>
          {description && <p className="muted">{description}</p>}
        </header>
        {children}
      </section>
    </main>
  );
}
