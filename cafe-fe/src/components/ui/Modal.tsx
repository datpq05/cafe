import { useId, type ReactNode, type RefObject } from 'react';
import { X } from 'lucide-react';
import { useDialogFocus } from './useDialogFocus';

export interface ModalProps {
  open: boolean;
  title: string;
  description?: string;
  onClose: () => void;
  role?: 'dialog' | 'alertdialog';
  closeOnEsc?: boolean;
  closeOnBackdrop?: boolean;
  closeDisabled?: boolean;
  loading?: boolean;
  initialFocusRef?: RefObject<HTMLElement | null>;
  footer?: ReactNode;
  children: ReactNode;
}

/**
 * Accessible modal dialog with focus trap, Escape dismissal, and focus restoration.
 */
export function Modal({
  open,
  title,
  description,
  onClose,
  role = 'dialog',
  closeOnEsc = true,
  closeOnBackdrop = true,
  closeDisabled = false,
  loading = false,
  initialFocusRef,
  footer,
  children,
}: ModalProps) {
  const titleId = useId();
  const descriptionId = useId();
  const panelRef = useDialogFocus({ open, onClose, closeOnEsc: closeOnEsc && !loading, initialFocusRef });

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
      onClick={(e) => {
        if (!loading && closeOnBackdrop && e.target === e.currentTarget) {
          onClose();
        }
      }}
    >
      <div
        ref={panelRef}
        role={role}
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={description ? descriptionId : undefined}
        tabIndex={-1}
        className="flex max-h-[90vh] w-full max-w-lg flex-col rounded-[var(--radius-card)] border border-[var(--color-border)] bg-[var(--color-card)] text-[var(--color-text)] shadow-xl"
      >
        <header className="flex items-start justify-between gap-3 border-b border-[var(--color-border-subtle)] px-5 py-4">
          <div className="min-w-0">
            <h2 id={titleId} className="text-[16px] font-bold text-[var(--color-text)]">
              {title}
            </h2>
            {description && (
              <p id={descriptionId} className="mt-1 text-[14px] text-[var(--color-text-muted)]">
                {description}
              </p>
            )}
          </div>
          <button
            type="button"
            disabled={loading || closeDisabled}
            onClick={onClose}
            aria-label="Đóng"
            className="inline-flex h-[var(--touch-target-min)] w-[var(--touch-target-min)] shrink-0 items-center justify-center rounded-full border border-[var(--color-border)] bg-[var(--color-card)] text-[var(--color-text)] hover:bg-[var(--color-pill)] cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed"
          >
            <X className="h-4 w-4" />
          </button>
        </header>

        <div className="flex-1 overflow-y-auto px-5 py-4">{children}</div>

        {footer && (
          <footer className="flex flex-wrap items-center justify-end gap-2.5 border-t border-[var(--color-border-subtle)] px-5 py-3.5">
            {footer}
          </footer>
        )}
      </div>
    </div>
  );
}
