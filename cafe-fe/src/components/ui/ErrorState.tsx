import type { ReactNode } from 'react';
import { Button } from './Button';

export interface ErrorStateProps {
  title?: string;
  description: string;
  retryLabel?: string;
  onRetry?: () => void;
  icon?: ReactNode;
  className?: string;
}

/**
 * Error / offline state matching card 3 in `docs/canvas/States.dc.html`.
 */
export function ErrorState({
  title = 'Đã xảy ra lỗi',
  description,
  retryLabel = 'Thử lại',
  onRetry,
  icon,
  className = '',
}: ErrorStateProps) {
  return (
    <section
      role="alert"
      className={[
        'card col',
        className,
      ]
        .filter(Boolean)
        .join(' ')}
    >
      <div className="flex items-center gap-2.5 text-[var(--color-text)]">
        {icon && <span aria-hidden="true">{icon}</span>}
        <h2 className="text-[var(--text-md)] font-bold">{title}</h2>
      </div>
      <p className="mut">{description}</p>
      {onRetry && (
        <Button className="btn self-start" variant="secondary" onClick={onRetry}>
          {retryLabel}
        </Button>
      )}
    </section>
  );
}
