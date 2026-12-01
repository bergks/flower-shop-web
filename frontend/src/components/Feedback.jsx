export function Feedback({ error, message }) {
  if (!error && !message) {
    return null;
  }

  return (
    <div className={`notice notice--${error ? 'error' : 'info'}`} role={error ? 'alert' : 'status'}>
      {error?.message ?? message}
      {error?.correlationId && (
        <small className="notice__id">Код запроса {error.correlationId}</small>
      )}
    </div>
  );
}
