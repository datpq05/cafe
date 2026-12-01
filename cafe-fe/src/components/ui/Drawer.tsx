import { useId, type ReactNode } from 'react';
import { X } from 'lucide-react';
import { useDialogFocus } from './useDialogFocus';

export interface DrawerProps {
  open: boolean;
  title: string;
  onClose: () => void;
  side?: 'right' | 'bottom';
  closeOnEsc?: boolean;
  closeOnBackdrop?: boolean;
  children: ReactNode;
  footer?: ReactNode;
}

/**
 * Accessible slide-over drawer sharing focus-trap, Escape, and focus restoration.
 */
export function Drawer({
  open,
  title,
  onClose,
  side = 'right',
  closeOnEsc = true,
  closeOnBackdrop = true,
  children,
  footer,
}: DrawerProps) {
  const titleId = useId();
  const panelRef = useDialogFocus({ open, onClose, closeOnEsc });

  if (!open) return null;

  const sideClasses =
    side === 'bottom'
      ? 'inset-x-0 bottom-0 max-h-[90vh] w-full rounded-t-[var(--radius-card)]'
      : 'inset-y-0 right-0 h-full w-full max-w-md';

  return (
    <div
      className="fixed inset-0 z-50 bg-black/50"
      onClick={(e) => {
        if (closeOnBackdrop && e.target === e.currentTarget) {
          onClose();
        }
      }}
    >
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        className={[
          'fixed flex flex-col border border-[var(--color-border)] bg-[var(--color-bg)] text-[var(--color-text)] shadow-xl',
          sideClasses,
        ].join(' ')}
      >
        <header className="flex items-center justify-between gap-3 border-b border-[var(--color-border)] px-5 py-3.5">
          <h2 id={titleId} className="text-[16px] font-bold">
            {title}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng"
            className="inline-flex h-[var(--touch-target-min)] w-[var(--touch-target-min)] items-center justify-center rounded-full border border-[var(--color-border)] bg-[var(--color-card)] text-[var(--color-text)] hover:bg-[var(--color-pill)] cursor-pointer"
          >
            <X className="h-4 w-4" />
          </button>
        </header>
        <div className="flex-1 overflow-y-auto p-5">{children}</div>
        {footer && (
          <footer className="border-t border-[var(--color-border)] bg-[var(--color-card)] px-5 py-3.5">
            {footer}
          </footer>
        )}
      </div>
    </div>
  );
}
