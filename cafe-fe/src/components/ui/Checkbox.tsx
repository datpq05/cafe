import { useId, type InputHTMLAttributes } from 'react';

export interface CheckboxProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'type'> {
  label: string;
  description?: string;
  error?: string;
  ref?: React.Ref<HTMLInputElement>;
}

/**
 * Accessible checkbox with a 44px minimum touch target wrapper.
 */
export function Checkbox({
  id,
  label,
  description,
  error,
  className = '',
  ref,
  ...rest
}: CheckboxProps) {
  const autoId = useId();
  const checkboxId = id ?? autoId;

  return (
    <div className="flex flex-col gap-1">
      <label
        htmlFor={checkboxId}
        className={[
          'inline-flex min-h-[var(--touch-target-min)] items-center gap-3 cursor-pointer select-none',
          rest.disabled ? 'opacity-50 cursor-not-allowed' : '',
          className,
        ]
          .filter(Boolean)
          .join(' ')}
      >
        <input
          ref={ref}
          id={checkboxId}
          type="checkbox"
          aria-invalid={error ? true : undefined}
          className="h-5 w-5 rounded border border-[var(--color-border-input)] accent-[var(--color-accent)] cursor-pointer"
          {...rest}
        />
        <span className="flex flex-col">
          <span className="text-[14px] font-medium text-[var(--color-text)]">{label}</span>
          {description && (
            <span className="text-[12px] text-[var(--color-text-muted)]">{description}</span>
          )}
        </span>
      </label>
      {error && (
        <p role="alert" className="text-[12px] font-medium text-[var(--color-danger)]">
          {error}
        </p>
      )}
    </div>
  );
}
