import type { ReactNode } from 'react';
import { Inbox } from 'lucide-react';
import { Button } from './Button';

export interface EmptyStateProps {
  title?: string;
  description: string;
  actionLabel?: string;
  onAction?: () => void;
  icon?: ReactNode;
  className?: string;
}

/**
 * Empty data state matching card 2 in `docs/canvas/States.dc.html`.
 */
export function EmptyState({
  title = 'Chưa có dữ liệu',
  description,
  actionLabel,
  onAction,
  icon,
  className = '',
}: EmptyStateProps) {
  return (
    <section
      className={[
        'flex flex-col items-start gap-3 rounded-[var(--radius-card)] border border-[var(--color-border)] bg-[var(--color-card)] p-[18px]',
        className,
      ]
        .filter(Boolean)
        .join(' ')}
    >
      <div className="flex items-center gap-2.5 text-[var(--color-text)]">
        <span aria-hidden="true" className="text-[var(--color-text-muted)]">
          {icon ?? <Inbox className="h-5 w-5" />}
        </span>
        <h2 className="text-[16px] font-bold">{title}</h2>
      </div>
      <p className="text-[14px] text-[var(--color-text-muted)]">{description}</p>
      {actionLabel && onAction && (
        <Button variant="primary" onClick={onAction}>
          {actionLabel}
        </Button>
      )}
    </section>
  );
}
