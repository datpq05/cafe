import { useEffectEvent, useId, useLayoutEffect, useRef, useState, type ChangeEvent } from 'react';
import { formatVnd } from '../../utils/money';

export interface MoneyInputProps {
  value: number;
  onChange: (value: number) => void;
  onValidityChange?: (valid: boolean) => void;
  label?: string;
  error?: string;
  placeholder?: string;
  disabled?: boolean;
  id?: string;
  name?: string;
  minValue?: number;
  maxValue?: number;
  className?: string;
}

const NON_NEGATIVE_INT_REGEX = /^\d+$/;
const DIGITS_ERROR = 'Chỉ chấp nhận số nguyên không âm VND';

function rangeError(amount: number, min: number, max: number) {
  if (!Number.isSafeInteger(amount)) return 'Số tiền vượt quá giới hạn an toàn';
  if (amount < min) return `Số tiền tối thiểu là ${formatVnd(min)}`;
  if (amount > max) return `Số tiền tối đa là ${formatVnd(max)}`;
  return null;
}

function validateBounds(minValue: number, maxValue: number): void {
  if (
    !Number.isSafeInteger(minValue) ||
    minValue < 0 ||
    !Number.isSafeInteger(maxValue) ||
    maxValue < minValue
  ) {
    throw new RangeError(
      `Giới hạn tiền VND không hợp lệ: minValue=${minValue}, maxValue=${maxValue}`
    );
  }
}

/**
 * Integer VND currency input (Constitution II).
 * Rejects any non-integer, negative, decimal, or out-of-range string without auto-stripping.
 */
export function MoneyInput({
  value,
  onChange,
  onValidityChange,
  label,
  error,
  placeholder = '0',
  disabled = false,
  id,
  name,
  minValue = 0,
  maxValue = Number.MAX_SAFE_INTEGER,
  className = '',
}: MoneyInputProps) {
  validateBounds(minValue, maxValue);

  const autoId = useId();
  const inputId = id ?? autoId;
  const errorId = `${inputId}-error`;
  const inputRef = useRef<HTMLInputElement>(null);
  const safeValue = Number.isSafeInteger(value) && value >= 0 ? value : 0;
  const [draft, setDraft] = useState(safeValue === 0 ? '' : String(safeValue));
  const [rejectionError, setRejectionError] = useState<string | null>(null);
  const [previousValue, setPreviousValue] = useState(value);
  if (!Object.is(previousValue, value)) {
    setPreviousValue(value);
    if (Number(draft) !== value) setDraft(safeValue === 0 ? '' : String(safeValue));
    setRejectionError(null);
  }

  const handleChange = (event: ChangeEvent<HTMLInputElement>) => {
    const raw = event.target.value;
    if (raw !== '' && !NON_NEGATIVE_INT_REGEX.test(raw)) {
      setRejectionError(DIGITS_ERROR);
      return;
    }

    // After a rejected separator, appending digits would silently reinterpret the amount.
    if (rejectionError === DIGITS_ERROR && raw.length > draft.length) return;
    setDraft(raw);
    const parsed = Number(raw);
    const message = rangeError(parsed, minValue, maxValue);
    setRejectionError(message);
    if (!message) onChange(parsed);
  };

  const activeError = error || rejectionError || rangeError(Number(draft), minValue, maxValue);
  const valid = !activeError;
  const notifyValidity = useEffectEvent((next: boolean) => onValidityChange?.(next));
  useLayoutEffect(() => {
    inputRef.current?.setCustomValidity(activeError ?? '');
  }, [activeError]);
  useLayoutEffect(() => {
    notifyValidity(valid);
  }, [valid]);

  return (
    <div className={['flex flex-col gap-1.5 min-w-0', className].filter(Boolean).join(' ')}>
      {label && (
        <label htmlFor={inputId} className="text-[13px] font-semibold text-[var(--color-text)]">
          {label}
        </label>
      )}
      <div className="relative flex items-center">
        <input
          ref={inputRef}
          id={inputId}
          name={name}
          type="text"
          inputMode="numeric"
          value={draft}
          placeholder={placeholder}
          disabled={disabled}
          onChange={handleChange}
          onFocus={() => {
            if (rejectionError === DIGITS_ERROR) setRejectionError(null);
          }}
          onKeyDown={(event) => {
            if (event.ctrlKey || event.metaKey || event.altKey) return;
            const input = event.currentTarget;
            if (event.key.length === 1 && !NON_NEGATIVE_INT_REGEX.test(event.key)) {
              event.preventDefault();
              setRejectionError(DIGITS_ERROR);
            } else if (rejectionError === DIGITS_ERROR) {
              const replacesDraft = event.key.length === 1 && draft.length > 0 &&
                input.selectionStart === 0 && input.selectionEnd === draft.length;
              if (event.key === 'Backspace' || event.key === 'Delete' || replacesDraft) {
                setRejectionError(null);
              } else if (event.key.length === 1) {
                event.preventDefault();
              }
            }
          }}
          onPaste={(event) => {
            const text = event.clipboardData.getData('text');
            const input = event.currentTarget;
            const result = draft.slice(0, input.selectionStart ?? 0) + text + draft.slice(input.selectionEnd ?? draft.length);
            const message = NON_NEGATIVE_INT_REGEX.test(text)
              ? rangeError(Number(result), minValue, maxValue)
              : DIGITS_ERROR;
            setRejectionError(message);
            if (message) {
              event.preventDefault();
            }
          }}
          aria-invalid={activeError ? true : undefined}
          aria-describedby={activeError ? errorId : undefined}
          className={[
            'min-h-[var(--touch-target-min)] w-full rounded-[var(--radius-md)] border bg-[var(--color-card)] pl-3.5 pr-28 text-[14px] text-[var(--color-text)] tabular-nums placeholder:text-[var(--color-text-muted)] disabled:opacity-60 disabled:bg-[var(--color-pill)]',
            activeError ? 'border-[var(--color-danger)]' : 'border-[var(--color-border-input)]',
          ].join(' ')}
        />
        <span
          aria-hidden="true"
          className="pointer-events-none absolute right-3 text-[12px] font-semibold text-[var(--color-text-muted)] tabular-nums"
        >
          {Number.isSafeInteger(Number(draft)) ? formatVnd(Number(draft)) : ''}
        </span>
      </div>
      {activeError && (
        <p id={errorId} role="alert" className="text-[12px] font-medium text-[var(--color-danger)]">
          {activeError}
        </p>
      )}
    </div>
  );
}
