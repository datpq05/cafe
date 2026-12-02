import { useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { Badge, Button, Card, EmptyState, ErrorState, Input, Modal, Skeleton } from '../../components/ui';
import { useCategories, useProducts } from '../../features/menu/queries';
import { posService } from '../../services/pos.service';
import { usePosCart } from '../../stores/posCart';
import type { MenuProduct } from '../../types/menu';
import { formatVnd } from '../../utils/money';

export function PosMainPage() {
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  const [categoryId, setCategoryId] = useState(0);
  const [pickProduct, setPickProduct] = useState<MenuProduct | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const submittingRef = useRef(false);
  const [submitError, setSubmitError] = useState('');
  const [warnings, setWarnings] = useState<string[]>([]);

  const {
    channel, tableId, note, lines, idempotencyKey,
    setChannel, setTableId, setNote, addLine, setQuantity, clear,
  } = usePosCart();

  const shiftQuery = useQuery({
    queryKey: ['pos-cash-shift', 'POS-1'],
    queryFn: ({ signal }) => posService.currentCashShift('POS-1', signal),
    retry: false,
  });

  const tablesQuery = useQuery({
    queryKey: ['pos-tables'],
    queryFn: ({ signal }) => posService.tables(signal),
  });

  const categoriesQuery = useCategories();
  const productsQuery = useProducts({ q: q.trim() || undefined, categoryId: categoryId || undefined, size: 50 });

  const draftTotal = lines.reduce((sum, l) => sum + l.unitPrice * l.quantity, 0);

  function handleSelectProduct(product: MenuProduct) {
    if (product.status !== 'ACTIVE' || !product.variants.length) return;
    if (product.variants.length === 1) {
      const v = product.variants[0];
      addLine({
        productId: product.id,
        variantId: v.id,
        productName: product.name,
        variantName: v.name,
        unitPrice: v.price,
        notes: '',
        optionIds: [],
      });
      return;
    }
    setPickProduct(product);
  }

  async function handleSubmitOrder(mode: 'confirm' | 'pay') {
    if (!lines.length || submittingRef.current) return;
    if (channel === 'DINE_IN' && !tableId) {
      setSubmitError('Vui lòng chọn bàn cho đơn tại chỗ.');
      return;
    }
    submittingRef.current = true;
    setSubmitting(true);
    setSubmitError('');
    try {
      const created = await posService.createOrder(
        {
          channel,
          tableId: channel === 'DINE_IN' ? tableId ?? undefined : undefined,
          note: note.trim() || undefined,
          items: lines.map((l) => ({
            variantId: l.variantId,
            quantity: l.quantity,
            note: l.notes || undefined,
            optionValueIds: l.optionIds,
          })),
        },
        idempotencyKey,
      );
      if (created.warnings?.length) {
        setWarnings(created.warnings);
      }
      if (mode === 'confirm' && channel === 'DINE_IN') {
        await posService.confirmOrder(created.id);
        clear();
        void navigate(`/pos/orders/${created.id}`);
      } else {
        clear();
        void navigate(`/pos/pay/${created.id}`);
      }
    } catch (err) {
      setSubmitError(err instanceof Error ? err.message : 'Không tạo được đơn.');
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  }

  return (
    <main className="mx-auto grid max-w-6xl gap-4 p-4 lg:grid-cols-[1fr_360px]">
      <div className="grid content-start gap-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h1 className="font-serif text-2xl font-bold">Bán hàng</h1>
          <div className="flex items-center gap-2">
            {shiftQuery.data ? (
              <Badge variant="success">Ca két đang mở ({shiftQuery.data.register})</Badge>
            ) : !shiftQuery.isPending ? (
              <div className="flex items-center gap-2">
                <Badge variant="warning">Chưa mở ca két</Badge>
                <Link className="text-sm font-semibold underline" to="/pos/open-shift">Mở ca ngay</Link>
              </div>
            ) : null}
          </div>
        </div>

        <div className="flex gap-2 overflow-x-auto">
          {[{ id: 0, name: 'Tất cả' }, ...(categoriesQuery.data ?? [])].map((cat) => (
            <Button
              key={cat.id}
              size="sm"
              variant={categoryId === cat.id ? 'primary' : 'secondary'}
              onClick={() => setCategoryId(cat.id)}
            >
              {cat.name}
            </Button>
          ))}
        </div>

        <Input label="Tìm món nhanh" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Nhập tên hoặc mã món" />

        {productsQuery.isPending ? (
          <Skeleton title="Đang tải thực đơn POS" />
        ) : productsQuery.isError ? (
          <ErrorState description={productsQuery.error.message} onRetry={() => void productsQuery.refetch()} />
        ) : !productsQuery.data.items.length ? (
          <EmptyState title="Không có món phù hợp" description="Thử tìm với từ khóa khác." />
        ) : (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
            {productsQuery.data.items.map((p) => {
              const soldOut = p.status !== 'ACTIVE';
              return (
                <button
                  key={p.id}
                  type="button"
                  disabled={soldOut}
                  onClick={() => handleSelectProduct(p)}
                  className="grid gap-1 rounded-[var(--radius-card)] border border-[var(--color-border)] bg-[var(--color-card)] p-3 text-left transition hover:border-[var(--color-accent)] disabled:opacity-50"
                >
                  <span className="font-semibold">{p.name}</span>
                  <span className="text-sm text-[var(--color-muted)]">
                    {soldOut ? 'Tạm hết' : p.variants[0] ? formatVnd(p.variants[0].price) : '--'}
                  </span>
                </button>
              );
            })}
          </div>
        )}
      </div>

      <aside className="grid content-start gap-3 rounded-[var(--radius-card)] border border-[var(--color-border)] bg-[var(--color-card)] p-4">
        <div className="flex gap-2">
          <Button size="sm" variant={channel === 'DINE_IN' ? 'primary' : 'secondary'} onClick={() => setChannel('DINE_IN')}>
            Tại chỗ
          </Button>
          <Button size="sm" variant={channel === 'TAKEAWAY' ? 'primary' : 'secondary'} onClick={() => setChannel('TAKEAWAY')}>
            Mang đi
          </Button>
        </div>

        {channel === 'DINE_IN' && (
          <label className="grid gap-1 text-sm font-medium">
            Chọn bàn
            <select
              aria-label="Chọn bàn"
              className="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-card)] p-2"
              value={tableId ?? ''}
              onChange={(e) => setTableId(e.target.value ? Number(e.target.value) : null)}
            >
              <option value="">-- Chọn bàn --</option>
              {(tablesQuery.data ?? []).map((t) => (
                <option key={t.id} value={t.id}>
                  Bàn {t.code} ({t.area}) · {t.state}
                </option>
              ))}
            </select>
          </label>
        )}

        {!lines.length ? (
          <EmptyState title="Đơn nháp trống" description="Chạm vào món để thêm vào đơn." />
        ) : (
          <div className="grid gap-2">
            {lines.map((line, idx) => (
              <Card key={`${line.variantId}-${line.notes}-${idx}`}>
                <div className="flex items-center justify-between gap-2 text-sm">
                  <div>
                    <p className="font-semibold">{line.productName} ({line.variantName})</p>
                    <p className="text-xs text-[var(--color-muted)]">{formatVnd(line.unitPrice)}</p>
                  </div>
                  <div className="flex items-center gap-1">
                    <Button size="sm" onClick={() => setQuantity(idx, line.quantity - 1)}>−</Button>
                    <span className="px-1">{line.quantity}</span>
                    <Button size="sm" onClick={() => setQuantity(idx, line.quantity + 1)}>+</Button>
                  </div>
                </div>
              </Card>
            ))}
          </div>
        )}

        <Input label="Ghi chú đơn" value={note} onChange={(e) => setNote(e.target.value)} />

        <div className="flex justify-between border-t border-[var(--color-border)] pt-2 font-bold">
          <span>Tạm tính</span>
          <span>{formatVnd(draftTotal)}</span>
        </div>

        {warnings.length > 0 && (
          <div role="status" className="rounded-[var(--radius-md)] border border-[var(--color-warning)] p-2 text-xs">
            Cảnh báo nguyên liệu: {warnings.join('; ')}
          </div>
        )}

        {submitError && <p role="alert" className="text-sm font-medium text-[var(--color-danger)]">{submitError}</p>}

        <div className="grid grid-cols-2 gap-2">
          <Button
            variant="secondary"
            disabled={!lines.length || submitting || channel === 'TAKEAWAY'}
            onClick={() => void handleSubmitOrder('confirm')}
          >
            Gửi bếp
          </Button>
          <Button variant="primary" disabled={!lines.length || submitting} onClick={() => void handleSubmitOrder('pay')}>
            {submitting ? 'Đang tạo...' : 'Thu tiền'}
          </Button>
        </div>
      </aside>

      {pickProduct && (
        <Modal open title={`Chọn cỡ · ${pickProduct.name}`} onClose={() => setPickProduct(null)}>
          <div className="flex flex-wrap gap-2">
            {pickProduct.variants.map((v) => (
              <Button
                key={v.id}
                variant="secondary"
                onClick={() => {
                  addLine({
                    productId: pickProduct.id,
                    variantId: v.id,
                    productName: pickProduct.name,
                    variantName: v.name,
                    unitPrice: v.price,
                    notes: '',
                    optionIds: [],
                  });
                  setPickProduct(null);
                }}
              >
                {v.name} · {formatVnd(v.price)}
              </Button>
            ))}
          </div>
        </Modal>
      )}
    </main>
  );
}
