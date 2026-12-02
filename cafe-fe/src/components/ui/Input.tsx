import { useId, type InputHTMLAttributes } from 'react';

export interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  label?: string;
  hint?: string;
  error?: string;
  ref?: React.Ref<HTMLInputElement>;
}

/**
 * Accessible text input with label, hint, and error state (`tokens.css`).
 */
export function Input({
  id,
  label,
  hint,
  error,
  className = '',
  ref,
  ...rest
}: InputProps) {
  const autoId = useId();
  const inputId = id ?? autoId;
  const errorId = `${inputId}-error`;
  const hintId = `${inputId}-hint`;
  const describedBy = error ? errorId : hint ? hintId : undefined;

  return (
    <div className="flex flex-col gap-1.5 min-w-0">
      {label && (
        <label
          htmlFor={inputId}
          className="text-[13px] font-semibold text-[var(--color-text)]"
        >
          {label}
        </label>
      )}
      <input
        ref={ref}
        id={inputId}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy}
        className={[
          'min-h-[var(--touch-target-min)] w-full rounded-[var(--radius-md)] border bg-[var(--color-card)] px-3.5 text-[14px] text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] disabled:opacity-60 disabled:bg-[var(--color-pill)]',
          error ? 'border-[var(--color-danger)]' : 'border-[var(--color-border-input)]',
          className,
        ]
          .filter(Boolean)
          .join(' ')}
        {...rest}
      />
      {error && (
        <p id={errorId} role="alert" className="text-[12px] font-medium text-[var(--color-danger)]">
          {error}
        </p>
      )}
      {!error && hint && (
        <p id={hintId} className="text-[12px] text-[var(--color-text-muted)]">
          {hint}
        </p>
      )}
    </div>
  );
}
