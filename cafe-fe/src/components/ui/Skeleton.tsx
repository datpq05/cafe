export interface SkeletonProps {
  lines?: number;
  title?: string;
  className?: string;
}

const DEFAULT_WIDTHS = ['70%', '100%', '45%'];

/**
 * Loading state skeleton matching card 1 in `docs/canvas/States.dc.html`.
 */
export function Skeleton({ lines = 3, title, className = '' }: SkeletonProps) {
  return (
    <section
      aria-busy="true"
      aria-label={title ?? 'Đang tải dữ liệu'}
      className={[
        'flex flex-col gap-3 rounded-[var(--radius-card)] border border-[var(--color-border)] bg-[var(--color-card)] p-[18px]',
        className,
      ]
        .filter(Boolean)
        .join(' ')}
    >
      {title && <h2 className="text-[16px] font-bold text-[var(--color-text)]">{title}</h2>}
      {Array.from({ length: lines }).map((_, idx) => {
        const width = DEFAULT_WIDTHS[idx % DEFAULT_WIDTHS.length];
        return (
          <div
            key={idx}
            style={{ width }}
            className="h-[18px] animate-pulse rounded-[var(--radius-sm)] bg-[var(--color-pill)]"
          />
        );
      })}
    </section>
  );
}
