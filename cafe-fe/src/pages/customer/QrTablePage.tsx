import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import { Button, Card, ErrorState, Skeleton } from '../../components/ui';
import { publicOrderService } from '../../services/publicOrder.service';
import { useCustomerSession } from '../../stores/customerSession';

export function QrTablePage() {
  const { qrToken = '' } = useParams();
  const navigate = useNavigate();
  const setQrTable = useCustomerSession((s) => s.setQrTable);

  const query = useQuery({
    queryKey: ['public-table', qrToken],
    queryFn: ({ signal }) => publicOrderService.lookupTable(qrToken, signal),
    enabled: Boolean(qrToken),
    retry: false,
  });

  useEffect(() => {
    if (query.data && qrToken) {
      setQrTable({ qrToken, code: query.data.code, area: query.data.area });
    }
  }, [query.data, qrToken, setQrTable]);

  if (query.isPending) {
    return (
      <main className="mx-auto max-w-md p-4">
        <Skeleton title="Đang xác thực mã QR bàn" />
      </main>
    );
  }

  if (query.isError) {
    return (
      <main className="mx-auto grid max-w-md gap-4 p-4">
        <ErrorState
          title="Không nhận diện được bàn"
          description={query.error instanceof Error ? query.error.message : 'Mã QR bàn không hợp lệ hoặc bàn tạm ngừng phục vụ.'}
          onRetry={() => void query.refetch()}
        />
        <Button onClick={() => { setQrTable(null); void navigate('/menu'); }}>
          Đặt mang đi tại thực đơn
        </Button>
      </main>
    );
  }

  return (
    <main className="mx-auto grid max-w-md gap-4 p-4">
      <Card>
        <div className="grid gap-3">
          <p className="text-sm text-[var(--color-muted)]">Bàn đang phục vụ</p>
          <h1 className="font-serif text-2xl font-bold">
            Bàn {query.data.code} · {query.data.area}
          </h1>
          <p className="text-sm">Bạn có thể chọn món ngay, đơn sẽ gắn trực tiếp vào bàn này.</p>
          <div className="flex flex-wrap gap-2">
            <Button variant="primary" onClick={() => void navigate('/menu')}>
              Chọn món ngay
            </Button>
            <Link className="inline-flex items-center px-3 text-sm font-semibold underline" to="/cart">
              Xem giỏ hàng
            </Link>
          </div>
        </div>
      </Card>
    </main>
  );
}
