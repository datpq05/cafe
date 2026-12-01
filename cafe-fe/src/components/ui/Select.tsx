import { useId, type ReactNode, type SelectHTMLAttributes } from 'react';

export interface SelectOption {
  value: string;
  label: string;
  disabled?: boolean;
}

export interface SelectProps extends SelectHTMLAttributes<HTMLSelectElement> {
  label?: string;
  hint?: string;
  error?: string;
  options?: SelectOption[];
  children?: ReactNode;
  ref?: React.Ref<HTMLSelectElement>;
}

/**
 * Accessible select control styled consistently with `Input`.
 */
export function Select({
  id,
  label,
  hint,
  error,
  options,
  children,
  className = '',
  ref,
  ...rest
}: SelectProps) {
  const autoId = useId();
  const selectId = id ?? autoId;
  const errorId = `${selectId}-error`;
  const hintId = `${selectId}-hint`;
  const describedBy = error ? errorId : hint ? hintId : undefined;

  return (
    <div className="flex flex-col gap-1.5 min-w-0">
      {label && (
        <label
          htmlFor={selectId}
          className="text-[13px] font-semibold text-[var(--color-text)]"
        >
          {label}
        </label>
      )}
      <select
        ref={ref}
        id={selectId}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy}
        className={[
          'min-h-[var(--touch-target-min)] w-full rounded-[var(--radius-md)] border bg-[var(--color-card)] px-3.5 text-[14px] text-[var(--color-text)] disabled:opacity-60 disabled:bg-[var(--color-pill)]',
          error ? 'border-[var(--color-danger)]' : 'border-[var(--color-border-input)]',
          className,
        ]
          .filter(Boolean)
          .join(' ')}
        {...rest}
      >
        {options
          ? options.map((opt) => (
              <option key={opt.value} value={opt.value} disabled={opt.disabled}>
                {opt.label}
              </option>
            ))
          : children}
      </select>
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
