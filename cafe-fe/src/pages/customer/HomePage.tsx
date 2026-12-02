import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { Header } from '../../components/Header';
import { Badge, Button, Card, EmptyState, ErrorState, Skeleton } from '../../components/ui';
import { useCartPreview, useProducts } from '../../features/menu/queries';
import { customerService } from '../../services/customer.service';
import { useCustomerSession } from '../../stores/customerSession';
import { formatVnd } from '../../utils/money';

export function HomePage() {
  const navigate = useNavigate();
  const cart = useCartPreview();
  const { session, qrTable, lastGuestToken } = useCustomerSession();
  const productsQuery = useProducts({ page: 0, size: 20 });

  const loyaltyQuery = useQuery({
    queryKey: ['customer-loyalty-home'],
    queryFn: ({ signal }) => customerService.loyalty(signal),
    enabled: Boolean(session),
  });

  const items = productsQuery.data?.items ?? [];
  const bestSellers = items.filter((p) => p.badge === 'BEST' || p.badge === 'BEST_SELLER');
  const newProducts = items.filter((p) => p.badge === 'NEW');

  return (
    <>
      <Header cartCount={cart.quantity} onOpenCart={() => void navigate('/cart')} />
      <main className="mx-auto grid max-w-5xl gap-5 px-4 pt-4 pb-24">
        <section className="grid gap-3 rounded-[var(--radius-card)] border border-[var(--color-border)] bg-[var(--color-card)] p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h1 className="font-serif text-2xl font-bold">Artisan Cafe</h1>
              <p className="text-sm text-[var(--color-muted)]">Cà phê rang xay & bánh ngọt tươi mỗi ngày</p>
            </div>
            {qrTable && <Badge variant="info">Bàn {qrTable.code} · {qrTable.area}</Badge>}
          </div>
          {session ? (
            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[var(--color-border)] pt-3 text-sm">
              <span>
                Xin chào <strong>{session.customer.fullName}</strong> ·{' '}
                {loyaltyQuery.data ? `${loyaltyQuery.data.pointsBalance} điểm (${loyaltyQuery.data.currentTier.name})` : `${session.customer.pointsBalance} điểm`}
              </span>
              <div className="flex gap-3">
                <Link className="font-semibold underline" to="/loyalty">Điểm & Quà</Link>
                <Link className="font-semibold underline" to="/favorites">Yêu thích</Link>
                <Link className="font-semibold underline" to="/notifications">Thông báo</Link>
              </div>
            </div>
          ) : (
            <div className="flex flex-wrap gap-2">
              <Button variant="primary" size="sm" onClick={() => void navigate('/menu')}>Xem thực đơn</Button>
              <Button variant="secondary" size="sm" onClick={() => void navigate('/login')}>Đăng nhập tích điểm</Button>
            </div>
          )}
          {lastGuestToken && (
            <p className="text-sm">
              Đơn gần nhất:{' '}
              <Link className="font-semibold underline" to={`/orders/${lastGuestToken}`}>
                Theo dõi ngay
              </Link>
            </p>
          )}
        </section>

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
            <section className="grid gap-3">
              <div className="flex items-center justify-between">
                <h2 className="font-serif text-xl font-bold">Bán chạy</h2>
                <Link className="text-sm font-semibold underline" to="/menu">Tất cả món</Link>
              </div>
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                {(bestSellers.length ? bestSellers : items.slice(0, 4)).slice(0, 4).map((p) => (
                  <Card key={p.id}>
                    <div className="grid gap-1">
                      <span className="font-semibold">{p.name}</span>
                      <span className="text-sm text-[var(--color-muted)]">
                        {p.variants[0] ? formatVnd(p.variants[0].price) : 'Liên hệ'}
                      </span>
                      <Link className="mt-1 text-xs font-semibold underline" to={`/menu/${p.id}`}>
                        Chọn món
                      </Link>
                    </div>
                  </Card>
                ))}
              </div>
            </section>

            <section className="grid gap-3">
              <h2 className="font-serif text-xl font-bold">Món mới</h2>
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                {(newProducts.length ? newProducts : items.slice(-4)).slice(0, 4).map((p) => (
                  <Card key={p.id}>
                    <div className="grid gap-1">
                      <span className="font-semibold">{p.name}</span>
                      <span className="text-sm text-[var(--color-muted)]">
                        {p.variants[0] ? formatVnd(p.variants[0].price) : 'Liên hệ'}
                      </span>
                      <Link className="mt-1 text-xs font-semibold underline" to={`/menu/${p.id}`}>
                        Xem chi tiết
                      </Link>
                    </div>
                  </Card>
                ))}
              </div>
            </section>
          </>
        )}

        <section className="flex flex-wrap gap-3 text-sm font-semibold">
          <Link className="underline" to="/queue">Bảng gọi số mang đi</Link>
          <Link className="underline" to="/orders">Lịch sử đơn hàng</Link>
        </section>
      </main>
    </>
  );
}
