import type { ReactNode } from 'react';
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
        'card col',
        className,
      ]
        .filter(Boolean)
        .join(' ')}
    >
      <div className="flex items-center gap-2.5 text-[var(--color-text)]">
        {icon && <span aria-hidden="true" className="mut">{icon}</span>}
        <h2 className="text-[var(--text-md)] font-bold">{title}</h2>
      </div>
      <p className="mut">{description}</p>
      {actionLabel && onAction && (
        <Button className="btn p self-start" variant="primary" onClick={onAction}>
          {actionLabel}
        </Button>
      )}
    </section>
  );
}
