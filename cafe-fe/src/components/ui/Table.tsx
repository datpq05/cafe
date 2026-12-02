import type { ReactNode } from 'react';

export interface TableColumn<T> {
  key: string;
  header: string;
  align?: 'left' | 'right' | 'center';
  render: (row: T) => ReactNode;
}

export interface TableProps<T> {
  columns: Array<TableColumn<T>>;
  rows: T[];
  rowKey: (row: T) => string | number;
  caption?: string;
  className?: string;
}

const ALIGN_CLASSES: Record<'left' | 'right' | 'center', string> = {
  left: 'text-left',
  right: 'text-right tabular-nums',
  center: 'text-center',
};

/**
 * Responsive horizontal-scroll table matching `.tw` and `.tr` in `docs/canvas/ui.css`.
 */
export function Table<T>({
  columns,
  rows,
  rowKey,
  caption,
  className = '',
}: TableProps<T>) {
  return (
    <div className={['overflow-x-auto', className].filter(Boolean).join(' ')}>
      <table className="w-full min-w-[640px] border-collapse text-[14px] tabular-nums">
        {caption && <caption className="sr-only">{caption}</caption>}
        <thead>
          <tr className="border-b border-[var(--color-border-subtle)] text-[12px] font-semibold text-[var(--color-text-muted)]">
            {columns.map((col) => (
              <th
                key={col.key}
                scope="col"
                className={['px-2 py-2.5', ALIGN_CLASSES[col.align ?? 'left']].join(' ')}
              >
                {col.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr
              key={rowKey(row)}
              className="border-b border-[var(--color-border-subtle)] last:border-b-0"
            >
              {columns.map((col) => (
                <td
                  key={col.key}
                  className={['px-2 py-3 text-[var(--color-text)]', ALIGN_CLASSES[col.align ?? 'left']].join(' ')}
                >
                  {col.render(row)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
