import { useId } from 'react';

export interface SwitchProps {
  checked: boolean;
  onChange: (checked: boolean) => void;
  label: string;
  disabled?: boolean;
  id?: string;
}

/**
 * Accessible toggle switch (`role="switch"`) styled after `.sw` in `docs/canvas/ui.css`.
 */
export function Switch({ checked, onChange, label, disabled = false, id }: SwitchProps) {
  const autoId = useId();
  const switchId = id ?? autoId;

  return (
    <div className="inline-flex min-h-[var(--touch-target-min)] items-center gap-2">
      <button
        id={switchId}
        type="button"
        role="switch"
        aria-checked={checked}
        disabled={disabled}
        onClick={() => onChange(!checked)}
        className="inline-flex min-h-[var(--touch-target-min)] min-w-[var(--touch-target-min)] shrink-0 items-center justify-center rounded-full cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed"
      >
        <span
          aria-hidden="true"
          className={[
            'relative inline-flex h-[22px] w-[38px] items-center rounded-[20px] transition-colors',
            checked ? 'bg-[var(--color-success)]' : 'bg-[var(--color-switch-off)]',
          ].join(' ')}
        >
          <span
            className={[
              'inline-block h-4 w-4 rounded-full bg-[var(--color-card)] transition-transform',
              checked ? 'translate-x-[19px]' : 'translate-x-[3px]',
            ].join(' ')}
          />
        </span>
      </button>
      <label
        htmlFor={switchId}
        className="inline-flex min-h-[var(--touch-target-min)] items-center text-[14px] font-medium text-[var(--color-text)] cursor-pointer select-none"
      >
        {label}
      </label>
    </div>
  );
}
