import type { ReactNode } from 'react';
import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react';

export type ToastVariant = 'info' | 'success' | 'warning' | 'error';

export interface ToastProps {
  message: string;
  variant?: ToastVariant;
  onClose?: () => void;
  className?: string;
}

const TOAST_STYLES: Record<ToastVariant, { container: string; icon: ReactNode }> = {
  info: {
    container: 'bg-[var(--color-info-bg)] text-[var(--color-info-text)] border-[var(--color-info-border)]',
    icon: <Info className="h-4 w-4 shrink-0" />,
  },
  success: {
    container: 'bg-[var(--color-success-bg)] text-[var(--color-success-text)] border-[var(--color-border)]',
    icon: <CheckCircle2 className="h-4 w-4 shrink-0" />,
  },
  warning: {
    container: 'bg-[var(--color-warning-bg)] text-[var(--color-warning-note-text)] border-[var(--color-warning-border)]',
    icon: <AlertCircle className="h-4 w-4 shrink-0" />,
  },
  error: {
    container: 'bg-[var(--color-danger-bg)] text-[var(--color-danger-text)] border-[var(--color-danger-border)]',
    icon: <AlertCircle className="h-4 w-4 shrink-0" />,
  },
};

/**
 * Non-blocking feedback toast replacing browser `alert()`.
 */
export function Toast({ message, variant = 'info', onClose, className = '' }: ToastProps) {
  const style = TOAST_STYLES[variant];
  const role = variant === 'error' || variant === 'warning' ? 'alert' : 'status';

  return (
    <div
      role={role}
      className={[
        'inline-flex items-center gap-2.5 rounded-[var(--radius-lg)] border px-3.5 py-2.5 text-[13px] font-semibold',
        style.container,
        className,
      ]
        .filter(Boolean)
        .join(' ')}
    >
      <span aria-hidden="true">{style.icon}</span>
      <span className="flex-1">{message}</span>
      {onClose && (
        <button
          type="button"
          onClick={onClose}
          aria-label="Đóng thông báo"
          className="inline-flex min-h-[var(--touch-target-min)] min-w-[var(--touch-target-min)] items-center justify-center rounded-full hover:opacity-75 cursor-pointer"
        >
          <X className="h-4 w-4" />
        </button>
      )}
    </div>
  );
}
