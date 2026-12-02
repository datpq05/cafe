import { useState } from 'react';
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
    <section aria-label={title} className="col">
      <div className="sb">
        <h2>{title}</h2>
        <button type="button" className="btn s" onClick={() => setTableView((v) => !v)}>
          {tableView ? 'Xem biểu đồ' : 'Xem dạng bảng'}
        </button>
      </div>

      {!tableView && !isMoney ? (
        <div className="chart" style={{ height: 210 }} role="img" aria-label={title}>
          {data.map((d) => {
            const pct = Math.max(0, Math.round((Math.max(0, d.value) / max) * 100));
            return (
              <div key={d.key}>
                <span>{formatVal(d.value)}</span>
                <i style={{ height: `${Math.max(pct, d.value > 0 ? 2 : 0) * 1.4}px` }} />
                <span className="mut">{d.label}</span>
              </div>
            );
          })}
        </div>
      ) : null}

      {!tableView && isMoney ? (
        <div className="col" role="img" aria-label={title}>
          {data.map((d) => {
            const pct = Math.max(0, Math.round((Math.max(0, d.value) / max) * 100));
            return (
              <div key={d.key} className="col g4">
                <div className="sb">
                  <span>{d.label}</span>
                  <b className="num">{formatVal(d.value)}</b>
                </div>
                <div className="bar"><i style={{ width: `${pct}%` }} /></div>
              </div>
            );
          })}
        </div>
      ) : null}

      <table className={tableView ? 'grid-t' : 'sr-only'}>
        <thead>
          <tr>
            <th>Mục</th>
            <th className="r">Giá trị</th>
          </tr>
        </thead>
        <tbody>
          {data.map((d) => (
            <tr key={d.key}>
              <td>{d.label}</td>
              <td className="r">{formatVal(d.value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
