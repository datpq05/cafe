import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { Header } from '../../components/Header';
import { EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { useCartPreview, useProducts } from '../../features/menu/queries';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';
import { formatVnd } from '../../utils/money';
import { ProductImage } from '../../features/menu/ProductGrid';

export function HomePage() {
  const navigate = useNavigate();
  const cart = useCartPreview();
  const { session, qrTable, lastGuestToken } = useCustomerSession();
  const productsQuery = useProducts({ page: 0, size: 20 });

  const loyaltyQuery = useQuery({
    queryKey: ['customer-loyalty', session?.customer.id],
    queryFn: ({ signal }) => customerService.loyalty(signal),
    enabled: Boolean(session),
  });
  const meQuery = useQuery({
    queryKey: ['customer-me', session?.customer.id],
    queryFn: ({ signal }) => customerService.me(signal),
    enabled: Boolean(session),
  });

  const items = productsQuery.data?.items ?? [];
  const bestSellers = items.filter((p) => p.badge === 'BEST' || p.badge === 'BEST_SELLER');
  const newProducts = items.filter((p) => p.badge === 'NEW');

  const productCard = (p: (typeof items)[number], linkLabel: string) => (
    <article key={p.id} className="card col g6" style={{ padding: 10 }}>
      <div className="h-28 overflow-hidden rounded-[var(--radius-lg)]"><ProductImage product={p} /></div>
      <b>{p.name}</b>
      <div className="sb">
        <span className="num">{p.variants[0] ? formatVnd(p.variants[0].price) : 'Liên hệ'}</span>
        <Link className="back" to={`/menu/${p.id}`} aria-label={`${linkLabel} ${p.name}`}>+</Link>
      </div>
    </article>
  );
  const grid = { display: 'grid', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 12 } as const;

  return (
    <>
      <Header cartCount={cart.quantity} onOpenCart={() => void navigate('/cart')} />
      <main className="ph">
        <div className="scr">
          <div className="sb">
            <h1 className="serif b7" style={{ fontSize: 22, letterSpacing: 3 }}>ARTISAN</h1>
            {session && <Link className="btn s" to="/notifications">Thông báo{meQuery.data?.unreadNotificationCount != null ? ` (${meQuery.data.unreadNotificationCount} chưa đọc)` : ''}</Link>}
          </div>
          <p className="mut sm">Cà phê rang xay & bánh ngọt tươi mỗi ngày</p>
          {qrTable && (
            <div className="note">
              <b>Bạn đang ở bàn {qrTable.code} · {qrTable.area}.</b> Món gọi sẽ mang tới bàn.
            </div>
          )}
          {session ? (
            <>
              <Link className="opt" to="/loyalty">
                <span>
                  <b>Xin chào {session.customer.fullName}</b>
                  <br />
                  <span className="sm mut">
                    {loyaltyQuery.data ? `${loyaltyQuery.data.pointsBalance} điểm (${loyaltyQuery.data.currentTier.name})` : `${session.customer.pointsBalance} điểm`}
                  </span>
                </span>
                <span className="acc b7">Điểm & Quà</span>
              </Link>
              {loyaltyQuery.isPending && <p>Đang tải điểm thành viên...</p>}
              {loyaltyQuery.isError && <p role="alert">{loyaltyQuery.error.message}</p>}
              {loyaltyQuery.data?.tierProgressPercent != null && (
                <div className="col g6">
                  <div className="bar" role="progressbar" aria-label="Tiến độ hạng thành viên" aria-valuemin={0} aria-valuemax={100} aria-valuenow={loyaltyQuery.data.tierProgressPercent}>
                    <i style={{ width: `${loyaltyQuery.data.tierProgressPercent}%` }} />
                  </div>
                  <span className="sm">{loyaltyQuery.data.nextTier ? `Còn ${formatVnd(loyaltyQuery.data.amountToNextTier)} chi tiêu để lên hạng ${loyaltyQuery.data.nextTier.name}` : 'Bạn đang ở hạng cao nhất'}</span>
                </div>
              )}
              {meQuery.isError && <p role="alert">{meQuery.error.message}</p>}
              <Link className="btn" to="/favorites">Yêu thích</Link>
            </>
          ) : (
            <div className="row">
              <button type="button" className="btn a" onClick={() => void navigate('/menu')}>Xem thực đơn</button>
              <button type="button" className="btn" onClick={() => void navigate('/login')}>Đăng nhập tích điểm</button>
            </div>
          )}
          {lastGuestToken && (
            <Link className="opt" to={`/orders/${lastGuestToken}`}>
              <span><b>Đơn gần nhất</b></span>
              <span className="acc b7">Theo dõi ngay</span>
            </Link>
          )}

          {productsQuery.isPending ? (
            <Skeleton title="Đang tải món nổi bật" />
          ) : productsQuery.isError ? (
            <ErrorState
              title="Không tải được trang chủ"
              description={productsQuery.error instanceof Error ? productsQuery.error.message : 'Vui lòng thử lại.'}
              onRetry={() => void productsQuery.refetch()}
            />
          ) : !items.length ? (
            <EmptyState title="Thực đơn chưa có món" description="Vui lòng quay lại sau." />
          ) : (
            <>
              <div className="sb">
                <h2>Bán chạy</h2>
                <Link className="acc b7 sm" to="/menu">Tất cả món</Link>
              </div>
              <div style={grid}>
                {(bestSellers.length ? bestSellers : items.slice(0, 4)).slice(0, 4).map((p) => productCard(p, 'Chọn'))}
              </div>
              <h2>Món mới</h2>
              <div style={grid}>
                {(newProducts.length ? newProducts : items.slice(-4)).slice(0, 4).map((p) => productCard(p, 'Xem chi tiết'))}
              </div>
            </>
          )}

          <div className="row sm b7">
            <Link className="acc" to="/queue">Bảng gọi số mang đi</Link>
            <Link className="acc" to="/orders">Lịch sử đơn hàng</Link>
          </div>
        </div>
      </main>
    </>
  );
}
