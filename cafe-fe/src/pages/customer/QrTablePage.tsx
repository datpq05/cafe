import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import { ErrorState, Skeleton } from '../../components/ui';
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
      <main className="ph">
        <div className="scr">
          <Skeleton title="Đang xác thực mã QR bàn" />
        </div>
      </main>
    );
  }

  if (query.isError) {
    return (
      <main className="ph">
        <div className="scr">
          <ErrorState
            title="Không nhận diện được bàn"
            description={query.error instanceof Error ? query.error.message : 'Mã QR bàn không hợp lệ hoặc bàn tạm ngừng phục vụ.'}
            onRetry={() => void query.refetch()}
          />
          <button type="button" className="btn" onClick={() => { setQrTable(null); void navigate('/menu'); }}>
            Đặt mang đi tại thực đơn
          </button>
        </div>
      </main>
    );
  }

  return (
    <main className="ph">
      <div className="scr">
        <div className="sb">
          <span className="serif b7" style={{ fontSize: 22, letterSpacing: 3 }}>ARTISAN</span>
        </div>
        <section className="card col">
          <p className="mut sm">Bàn đang phục vụ</p>
          <h1>
            Bàn {query.data.code} · {query.data.area}
          </h1>
          <p className="note">Bạn có thể chọn món ngay, đơn sẽ gắn trực tiếp vào bàn này.</p>
        </section>
      </div>
      <div className="ft">
        <button type="button" className="btn a" onClick={() => void navigate('/menu')}>
          Chọn món ngay
        </button>
        <Link className="btn" to="/cart">
          Xem giỏ hàng
        </Link>
      </div>
    </main>
  );
}
