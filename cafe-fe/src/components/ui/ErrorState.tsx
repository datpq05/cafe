import type { ReactNode } from 'react';
import { AlertTriangle } from 'lucide-react';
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
        'flex flex-col items-start gap-3 rounded-[var(--radius-card)] border border-[var(--color-danger-border)] bg-[var(--color-card)] p-[18px]',
        className,
      ]
        .filter(Boolean)
        .join(' ')}
    >
      <div className="flex items-center gap-2.5 text-[var(--color-danger)]">
        <span aria-hidden="true">{icon ?? <AlertTriangle className="h-5 w-5" />}</span>
        <h2 className="text-[16px] font-bold text-[var(--color-text)]">{title}</h2>
      </div>
      <p className="text-[14px] text-[var(--color-text-muted)]">{description}</p>
      {onRetry && (
        <Button variant="secondary" onClick={onRetry}>
          {retryLabel}
        </Button>
      )}
    </section>
  );
}
