import { useId, useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';

export function FormField({ label, type = 'text', as = 'input', error, hint, children, ...inputProps }) {
  const id = useId();
  const [visible, setVisible] = useState(false);
  const isPassword = as === 'input' && type === 'password';
  const Control = as;
  const describedBy = [hint && `${id}-hint`, error && `${id}-error`].filter(Boolean).join(' ');
  const visibilityLabel = `${visible ? 'Скрыть' : 'Показать'} значение поля «${label}»`;

  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className="field__control">
        <Control
          {...inputProps}
          id={id}
          type={as === 'input' ? (visible ? 'text' : type) : undefined}
          className={isPassword ? 'field__password' : undefined}
          aria-invalid={Boolean(error)}
          aria-describedby={describedBy || undefined}
        >{children}</Control>
        {isPassword && (
          <button
            className="button button--icon field__toggle"
            type="button"
            aria-label={visibilityLabel}
            title={visibilityLabel}
            onClick={() => setVisible(!visible)}
          >
            {visible ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
          </button>
        )}
      </div>
      {hint && <p id={`${id}-hint`} className="field__hint">{hint}</p>}
      {error && <p id={`${id}-error`} className="field__error">{error}</p>}
    </div>
  );
}
