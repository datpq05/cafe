import { useRef, useState, type FormEvent } from 'react';
import { Delete } from 'lucide-react';
import { Button } from './Button';
import { Input } from './Input';
import { Modal } from './Modal';

export interface PinSubmitPayload {
  pin: string;
  employeeCode?: string;
}

export interface PinDialogProps {
  open: boolean;
  title?: string;
  description?: string;
  requireEmployeeCode?: boolean;
  minLength?: number;
  maxLength?: number;
  loading?: boolean;
  error?: string | null;
  onSubmit: (payload: PinSubmitPayload) => void;
  onCancel: () => void;
}

const KEYPAD_DIGITS = ['1', '2', '3', '4', '5', '6', '7', '8', '9'] as const;

/**
 * Masked numeric PIN approval dialog.
 * Keeps PIN strictly in ephemeral local state and clears it on close/submit.
 */
export function PinDialog(props: PinDialogProps) {
  if (!props.open) return null;
  return <PinDialogContent {...props} />;
}

function PinDialogContent({
  open,
  title = 'Xác thực mã PIN',
  description = 'Nhập mã PIN quản lý để xác nhận thao tác.',
  requireEmployeeCode = false,
  minLength = 4,
  maxLength = 6,
  loading = false,
  error = null,
  onSubmit,
  onCancel,
}: PinDialogProps) {
  const [employeeCode, setEmployeeCode] = useState('');
  const [pin, setPin] = useState('');
  const [localError, setLocalError] = useState<string | null>(null);

  const empInputRef = useRef<HTMLInputElement | null>(null);
  const pinInputRef = useRef<HTMLInputElement | null>(null);

  const handleClose = () => {
    setPin('');
    setEmployeeCode('');
    setLocalError(null);
    onCancel();
  };

  const appendDigit = (digit: string) => {
    setLocalError(null);
    setPin((prev) => (prev.length >= maxLength ? prev : `${prev}${digit}`));
  };

  const handleBackspace = () => {
    setLocalError(null);
    setPin((prev) => prev.slice(0, -1));
  };

  const handleClear = () => {
    setLocalError(null);
    setPin('');
  };

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();

    const trimmedEmp = employeeCode.trim();
    if (requireEmployeeCode && trimmedEmp === '') {
      setLocalError('Vui lòng nhập mã nhân viên');
      empInputRef.current?.focus();
      return;
    }

    if (pin.length < minLength) {
      setLocalError(`Mã PIN cần ít nhất ${minLength} chữ số`);
      pinInputRef.current?.focus();
      return;
    }

    const submittedPin = pin;
    setPin('');
    setLocalError(null);
    onSubmit({
      pin: submittedPin,
      employeeCode: requireEmployeeCode ? trimmedEmp : undefined,
    });
  };

  const activeError = localError ?? error ?? undefined;

  return (
    <Modal
      open={open}
      title={title}
      description={description}
      onClose={handleClose}
      loading={loading}
      initialFocusRef={requireEmployeeCode ? empInputRef : pinInputRef}
    >
      <form onSubmit={handleSubmit} className="flex flex-col gap-4" noValidate>
        {requireEmployeeCode && (
          <Input
            ref={empInputRef}
            label="Mã nhân viên"
            value={employeeCode}
            disabled={loading}
            autoComplete="off"
            placeholder="Ví dụ: NV01"
            onChange={(e) => {
              setLocalError(null);
              setEmployeeCode(e.target.value);
            }}
          />
        )}

        <Input
          ref={pinInputRef}
          label="Mã PIN"
          type="password"
          inputMode="numeric"
          autoComplete="off"
          maxLength={maxLength}
          disabled={loading}
          value={pin}
          placeholder={`Nhập ${minLength}–${maxLength} chữ số`}
          error={activeError}
          onChange={(e) => {
            setLocalError(null);
            setPin(e.target.value.replace(/\D/g, '').slice(0, maxLength));
          }}
        />

        <div aria-hidden="true" className="flex justify-center gap-2.5 py-1">
          {Array.from({ length: maxLength }).map((_, index) => {
            const filled = index < pin.length;
            return (
              <span
                key={index}
                className={[
                  'h-3 w-3 rounded-full border transition-colors',
                  filled
                    ? 'border-[var(--color-dark)] bg-[var(--color-dark)]'
                    : 'border-[var(--color-border-input)] bg-[var(--color-card)]',
                ].join(' ')}
              />
            );
          })}
        </div>

        <div className="grid grid-cols-3 gap-2" role="group" aria-label="Bàn phím số PIN">
          {KEYPAD_DIGITS.map((digit) => (
            <Button
              key={digit}
              variant="secondary"
              disabled={loading}
              aria-label={`Số ${digit}`}
              onClick={() => appendDigit(digit)}
            >
              {digit}
            </Button>
          ))}
          <Button
            variant="ghost"
            disabled={loading || pin.length === 0}
            aria-label="Xóa hết"
            onClick={handleClear}
          >
            Xóa hết
          </Button>
          <Button
            variant="secondary"
            disabled={loading}
            aria-label="Số 0"
            onClick={() => appendDigit('0')}
          >
            0
          </Button>
          <Button
            variant="secondary"
            disabled={loading || pin.length === 0}
            aria-label="Xóa một số"
            onClick={handleBackspace}
          >
            <Delete className="h-4 w-4" aria-hidden="true" />
          </Button>
        </div>

        <div className="flex flex-wrap justify-end gap-2.5 pt-2">
          <Button variant="secondary" onClick={handleClose} disabled={loading}>
            Hủy
          </Button>
          <Button type="submit" variant="primary" loading={loading}>
            Xác nhận
          </Button>
        </div>
      </form>
    </Modal>
  );
}
