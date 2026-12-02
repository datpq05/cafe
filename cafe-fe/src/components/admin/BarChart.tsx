import { useState } from 'react';
import { Button } from '../ui';
import { formatVnd } from '../../utils/money';

export interface BarDatum {
  key: string;
  label: string;
  value: number;
}

export interface BarChartProps {
  title: string;
  data: BarDatum[];
  isMoney?: boolean;
}

/**
 * Biểu đồ cột CSS một màu tự viết, trục bắt đầu từ 0 và luôn có bảng số liệu thay thế cho trình đọc màn hình.
 */
export function BarChart({ title, data, isMoney = false }: BarChartProps) {
  const [tableView, setTableView] = useState(false);
  const max = Math.max(1, ...data.map((d) => Math.max(0, d.value)));
  const formatVal = (v: number) => (isMoney ? formatVnd(v) : String(v));

  return (
    <section aria-label={title} className="grid gap-3">
      <div className="flex items-center justify-between gap-2">
        <h3 className="font-semibold">{title}</h3>
        <Button size="sm" variant="ghost" onClick={() => setTableView((v) => !v)}>
          {tableView ? 'Xem biểu đồ' : 'Xem dạng bảng'}
        </Button>
      </div>

      {!tableView ? (
        <div className="grid gap-2" role="img" aria-label={title}>
          {data.map((d) => {
            const pct = Math.max(0, Math.round((Math.max(0, d.value) / max) * 100));
            return (
              <div key={d.key} className="grid grid-cols-[120px_1fr_auto] items-center gap-2 text-xs">
                <span className="truncate font-medium">{d.label}</span>
                <div className="h-5 w-full rounded bg-[var(--color-pill)]">
                  <div
                    className="h-5 rounded bg-[var(--color-accent)] transition-all"
                    style={{ width: `${pct}%` }}
                  />
                </div>
                <span className="font-semibold">{formatVal(d.value)}</span>
              </div>
            );
          })}
        </div>
      ) : null}

      <table className={tableView ? 'w-full border-collapse text-left text-sm' : 'sr-only'}>
        <thead>
          <tr className="border-b border-[var(--color-border)]">
            <th className="py-1 pr-3">Mục</th>
            <th className="py-1 text-right">Giá trị</th>
          </tr>
        </thead>
        <tbody>
          {data.map((d) => (
            <tr key={d.key} className="border-b border-[var(--color-border)]">
              <td className="py-1 pr-3">{d.label}</td>
              <td className="py-1 text-right">{formatVal(d.value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
