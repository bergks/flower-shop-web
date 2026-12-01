import { Feedback } from '../components/Feedback.jsx';
import { refreshSwaggerAccess } from '../api/client.js';
import { useSubmission } from '../hooks/useSubmission.js';
import { useState } from 'react';

export function SwaggerAccessPage() {
  const { pending, error, submit } = useSubmission();
  const [copied, setCopied] = useState(false);

  function copyToken() {
    setCopied(false);
    submit(async () => {
      await navigator.clipboard.writeText(await refreshSwaggerAccess());
    }, () => setCopied(true));
  }

  function openSwagger() {
    submit(refreshSwaggerAccess, () => window.location.assign('/swagger-ui.html'));
  }

  return <section className="work-panel card work-stack">
    <h1>Swagger API</h1>
    <p>Скопируйте токен и откройте Swagger UI. Нажмите <strong>Authorize</strong> и вставьте токен.</p>
    <Feedback error={error} message={copied ? 'Токен скопирован.' : undefined} />
    <div className="work-actions">
      <button className="button button--secondary" type="button" disabled={pending} onClick={copyToken}>
        Скопировать токен
      </button>
      <button className="button button--primary" type="button" disabled={pending} onClick={openSwagger}>
        Открыть Swagger UI
      </button>
    </div>
  </section>;
}
