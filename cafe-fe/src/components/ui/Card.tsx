import type { HTMLAttributes, ReactNode } from 'react';

export interface CardProps extends HTMLAttributes<HTMLElement> {
  title?: string;
  action?: ReactNode;
  footer?: ReactNode;
  children: ReactNode;
}

/**
 * Surface container styled after `.card` in `docs/canvas/ui.css`.
 */
export function Card({
  title,
  action,
  footer,
  children,
  className = '',
  ...rest
}: CardProps) {
  return (
    <section
      className={[
        'rounded-[var(--radius-card)] border border-[var(--color-border)] bg-[var(--color-card)] p-[18px] min-w-0',
        className,
      ]
        .filter(Boolean)
        .join(' ')}
      {...rest}
    >
      {(title || action) && (
        <div className="mb-3 flex items-center justify-between gap-3">
          {title && <h2 className="text-[16px] font-bold text-[var(--color-text)]">{title}</h2>}
          {action}
        </div>
      )}
      {children}
      {footer && <div className="mt-4 pt-3 border-t border-[var(--color-border-subtle)]">{footer}</div>}
    </section>
  );
}
