import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { publicOrderService } from '../../services/publicOrder.service';

/** Màn hình TV gọi số (toàn màn hình, nền tối, không điều hướng). Dùng cùng nguồn dữ liệu với QueuePage. */
export function QueueBoardPage() {
  const query = useQuery({
    queryKey: ['public-queue'],
    queryFn: ({ signal }) => publicOrderService.queue(signal),
    refetchInterval: () => (typeof document !== 'undefined' && document.visibilityState === 'hidden' ? false : 5000),
  });

  useEffect(() => {
    const onVis = () => {
      if (document.visibilityState === 'visible') {
        void query.refetch();
      }
    };
    document.addEventListener('visibilitychange', onVis);
    return () => document.removeEventListener('visibilitychange', onVis);
  }, [query]);

  const serving = query.data?.serving ?? [];
  const preparing = query.data?.preparing ?? [];
  const [current, ...others] = serving;

  return (
    <div
      className="ui fixed inset-0 z-50 flex flex-wrap overflow-auto"
      style={{ background: 'var(--color-dark)', color: 'var(--color-text-on-dark)' }}
    >
      <main style={{ flex: '2 1 520px', padding: 48, display: 'flex', flexDirection: 'column', gap: 24 }}>
        <span className="serif" style={{ letterSpacing: 4, fontSize: 24 }}>ARTISAN</span>
        <h1 style={{ fontSize: 40 }}>Mời khách nhận món</h1>
        {query.isPending ? (
          <p role="status" style={{ fontSize: 24 }}>Đang tải bảng gọi số...</p>
        ) : query.isError ? (
          <p role="alert" style={{ fontSize: 24 }}>
            Không tải được hàng chờ.{' '}
            <button type="button" className="btn" style={{ color: 'var(--color-dark)' }} onClick={() => void query.refetch()}>
              Thử lại
            </button>
          </p>
        ) : current === undefined ? (
          <p style={{ fontSize: 28 }}>Chưa có số đang mời.</p>
        ) : (
          <>
            <b className="num" aria-label={`Số ${current}`} style={{ fontSize: 'clamp(120px, 18vw, 240px)', lineHeight: 1, color: 'var(--color-accent-on-dark)' }}>
              {current}
            </b>
            {!!query.data?.servingDetails?.find((detail) => detail.queueNumber === current)?.itemNames.length && (
              <p>{query.data.servingDetails.find((detail) => detail.queueNumber === current)?.itemNames.join(' · ')}</p>
            )}
            {others.length > 0 && (
              <div className="row num" style={{ gap: 20, fontSize: 48, fontWeight: 700 }}>
                {others.map((n) => (
                  <span key={n}>{n}</span>
                ))}
              </div>
            )}
          </>
        )}
      </main>
      <aside
        style={{
          flex: '1 1 320px',
          background: 'var(--color-bg)',
          color: 'var(--color-text)',
          padding: 48,
          display: 'flex',
          flexDirection: 'column',
          gap: 18,
        }}
      >
        <h2 style={{ fontSize: 28 }}>Đang pha</h2>
        {preparing.length ? (
          preparing.map((n) => (
            <div key={n} className="sb num" style={{ fontSize: 40, fontWeight: 700 }}>
              <span>{n}</span>
            </div>
          ))
        ) : (
          <p className="mut" style={{ fontSize: 20 }}>Không có đơn đang pha.</p>
        )}
        <hr className="hr" />
        <p className="mut" style={{ fontSize: 18 }}>Khách đặt trước vui lòng đọc số đơn tại quầy nhận món.</p>
      </aside>
    </div>
  );
}
