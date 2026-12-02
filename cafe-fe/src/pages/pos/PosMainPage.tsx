import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { Button, EmptyState, ErrorState, Modal, Skeleton } from '../../components/ui';
import { useCategories, useProducts } from '../../features/menu/queries';
import { posService } from '../../services/pos.service';
import { usePosCart } from '../../stores/posCart';
import type { MenuProduct } from '../../types/menu';
import type { PosOptionGroup, PosQuoteRequest } from '../../types/pos';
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
  const [selectedVariant, setSelectedVariant] = useState<number | null>(null);
  const [selectedOptions, setSelectedOptions] = useState<number[]>([]);
  const [selectionError, setSelectionError] = useState('');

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

  const quotePayload: PosQuoteRequest = {
    channel, pos: true,
    items: lines.map(l => ({ variantId: l.variantId, quantity: l.quantity, optionValueIds: l.optionIds })),
  };
  const quoteKey = JSON.stringify(quotePayload);
  const [debouncedQuote, setDebouncedQuote] = useState(quoteKey);
  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedQuote(quoteKey), 300);
    return () => window.clearTimeout(timer);
  }, [quoteKey]);
  const quoteQuery = useQuery({
    queryKey: ['pos-quote', debouncedQuote],
    queryFn: ({ signal }) => posService.quote(JSON.parse(debouncedQuote) as PosQuoteRequest, signal),
    enabled: lines.length > 0 && debouncedQuote === quoteKey,
    retry: false,
  });
  const quote = lines.length && debouncedQuote === quoteKey && !quoteQuery.isError ? quoteQuery.data : undefined;

  function handleSelectProduct(product: MenuProduct) {
    if (product.status !== 'ACTIVE' || product.availableForSale === false || !product.variants.length) return;
    const groups = (product as MenuProduct & { optionGroups?: PosOptionGroup[] }).optionGroups ?? [];
    if (product.variants.length === 1 && !groups.length) {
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
    setSelectedVariant(product.variants.length === 1 ? product.variants[0].id : null);
    setSelectedOptions(groups.flatMap(group => group.values.filter(value => value.default && value.available).map(value => value.id)));
    setSelectionError('');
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
    <>
      <div className="head">
        <h1>Bán hàng</h1>
        <div className="row">
          {shiftQuery.data ? (
            <span className="b g">Ca két đang mở ({shiftQuery.data.register})</span>
          ) : !shiftQuery.isPending ? (
            <>
              <span className="b y">Chưa mở ca két</span>
              <Link className="btn s" to="/pos/open-shift">Mở ca ngay</Link>
            </>
          ) : null}
          <Link className="btn" to="/pos/tables">Sơ đồ bàn</Link>
        </div>
      </div>
      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 18, flex: 1 }}>
        <section className="col" style={{ flex: '999 1 560px', minWidth: 0 }}>
          <input className="in" aria-label="Tìm món nhanh" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Tìm tên món hoặc mã món" />
          <div className="seg" style={{ alignSelf: 'flex-start' }}>
            {[{ id: 0, name: 'Tất cả' }, ...(categoriesQuery.data ?? [])].map((cat) => (
              <button key={cat.id} type="button" aria-pressed={categoryId === cat.id} onClick={() => setCategoryId(cat.id)}>
                {cat.name}
              </button>
            ))}
          </div>

          {productsQuery.isPending ? (
            <Skeleton title="Đang tải thực đơn POS" />
          ) : productsQuery.isError ? (
            <ErrorState description={productsQuery.error.message} onRetry={() => void productsQuery.refetch()} />
          ) : !productsQuery.data.items.length ? (
            <EmptyState title="Không có món phù hợp" description="Thử tìm với từ khóa khác." />
          ) : (
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(150px, 1fr))', gap: 12 }}>
              {productsQuery.data.items.map((p) => {
                const soldOut = p.status !== 'ACTIVE';
                return (
                  <button key={p.id} type="button" className="tbl" disabled={soldOut || p.availableForSale === false || !p.variants.length} onClick={() => handleSelectProduct(p)}>
                    <span className="b7">{p.name}</span>
                    <span className="sb" style={{ width: '100%' }}>
                      <span className="num">{p.variants[0] ? formatVnd(p.variants[0].price) : '--'}</span>
                       {soldOut && <span className="b r">Tạm hết</span>}
                       {!soldOut && p.availableForSale === false && <span className="b y">Ngoài giờ</span>}
                    </span>
                  </button>
                );
              })}
            </div>
          )}
        </section>

        <aside className="card col" style={{ flex: '1 1 360px', minWidth: 0 }} aria-label="Đơn đang tạo">
          <div className="sb">
            <h2>Đơn đang tạo</h2>
            <div className="seg">
              <button type="button" aria-pressed={channel === 'DINE_IN'} onClick={() => setChannel('DINE_IN')}>Tại chỗ</button>
              <button type="button" aria-pressed={channel === 'TAKEAWAY'} onClick={() => setChannel('TAKEAWAY')}>Mang đi</button>
            </div>
          </div>

          {channel === 'DINE_IN' && (
            <label className="f">Chọn bàn
              <select
                aria-label="Chọn bàn"
                className="in"
                value={tableId ?? ''}
                onChange={(e) => setTableId(e.target.value ? Number(e.target.value) : null)}
              >
                <option value="">-- Chọn bàn --</option>
                {(tablesQuery.data ?? []).map((t) => (
                  <option key={t.id} value={t.id}>
                    Bàn {t.code} ({t.area}) · {tableStatusLabel(t.state)}
                  </option>
                ))}
              </select>
            </label>
          )}

          <div className="col g6 grow">
            {!lines.length ? (
              <p className="note">Chưa có món. Chạm vào món bên trái để thêm.</p>
            ) : (
              lines.map((line, idx) => (
                <div key={`${line.variantId}-${line.notes}-${idx}`} className="sb" style={{ padding: '9px 0', borderBottom: '1px solid var(--color-border)' }}>
                  <div className="grow">
                    <div className="b7">{line.productName} ({line.variantName})</div>
                    {(line as typeof line & { optionDescription?: string }).optionDescription && <div className="sm mut">{(line as typeof line & { optionDescription?: string }).optionDescription}</div>}
                    {quote?.items[idx] && <div className="sm mut">{formatVnd(quote.items[idx].unitPrice)}</div>}
                  </div>
                  <div className="row g4">
                    <button type="button" className="back" aria-label="Bớt món" onClick={() => setQuantity(idx, line.quantity - 1)}>−</button>
                    <span className="b7 num" style={{ minWidth: 18, textAlign: 'center' }}>{line.quantity}</span>
                    <button type="button" className="back" aria-label="Thêm món" onClick={() => setQuantity(idx, line.quantity + 1)}>+</button>
                  </div>
                  <span className="b7 num r" style={{ minWidth: 78 }}>{quote?.items[idx] ? formatVnd(quote.items[idx].lineTotal) : '—'}</span>
                </div>
              ))
            )}
          </div>

          <label className="f">Ghi chú đơn
            <input className="in" value={note} onChange={(e) => setNote(e.target.value)} />
          </label>
          <p className="note">Khách hàng, hạng thành viên, điểm và mã ưu đãi được áp dụng ở màn Thu tiền sau khi tạo đơn.</p>

          <div className="sb">
            <b>Tạm tính</b>
            <b className="num" style={{ fontSize: 24 }}>{!lines.length ? '—' : quote ? formatVnd(quote.subtotal) : '—'}</b>
          </div>
          <div className="sb"><b>Tổng cộng</b><b className="num">{quote ? formatVnd(quote.total) : '—'}</b></div>
          {lines.length > 0 && (debouncedQuote !== quoteKey || quoteQuery.isPending || quoteQuery.isFetching) && <p role="status">Đang báo giá...</p>}
          {lines.length > 0 && debouncedQuote === quoteKey && quoteQuery.isError && <p role="alert">{quoteQuery.error.message}</p>}
          {!!quote?.warnings?.length && <p role="status" className="note y">Cảnh báo nguyên liệu: {quote.warnings.join('; ')}</p>}

          {warnings.length > 0 && (
            <div role="status" className="note y">Cảnh báo nguyên liệu: {warnings.join('; ')}</div>
          )}

          {submitError && <p role="alert" className="bad">{submitError}</p>}

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 10 }}>
            <button type="button" className="btn" disabled={!lines.length || submitting || channel === 'TAKEAWAY'} onClick={() => void handleSubmitOrder('confirm')}>
              Gửi bếp
            </button>
            <button type="button" className="btn a" disabled={!lines.length || submitting} onClick={() => void handleSubmitOrder('pay')}>
              {submitting ? 'Đang tạo...' : 'Thu tiền'}
            </button>
          </div>
        </aside>
      </div>

      {pickProduct && (
        <Modal open title={`Chọn cỡ · ${pickProduct.name}`} onClose={() => setPickProduct(null)}>
          <div className="col">
          <div className="flex flex-wrap gap-2">
            {pickProduct.variants.map((v) => (
              <Button
                key={v.id}
                variant="secondary"
                aria-pressed={selectedVariant === v.id}
                onClick={() => setSelectedVariant(v.id)}
              >
                {v.name} · {formatVnd(v.price)}
              </Button>
            ))}
          </div>
          {((pickProduct as MenuProduct & { optionGroups?: PosOptionGroup[] }).optionGroups ?? []).map(group => (
            <fieldset key={group.id}>
              <legend>{group.name} {group.required ? '(Bắt buộc)' : '(Tùy chọn)'} · chọn {group.minSelect}–{group.maxSelect}</legend>
              {group.values.map(value => (
                <label className="f" key={value.id}>
                  <input type="checkbox" checked={selectedOptions.includes(value.id)} disabled={!value.available} onChange={e => {
                    setSelectedOptions(current => e.target.checked ? [...current, value.id] : current.filter(id => id !== value.id));
                    setSelectionError('');
                  }} />
                  {value.name} · {formatVnd(value.price)}{!value.available ? ' · Tạm hết' : ''}
                </label>
              ))}
            </fieldset>
          ))}
          {selectionError && <p role="alert">{selectionError}</p>}
          <button type="button" className="btn p" onClick={() => {
            const variant = pickProduct.variants.find(v => v.id === selectedVariant);
            if (!variant) { setSelectionError('Vui lòng chọn cỡ.'); return; }
            const groups = (pickProduct as MenuProduct & { optionGroups?: PosOptionGroup[] }).optionGroups ?? [];
            const invalid = groups.find(group => {
              const count = group.values.filter(value => selectedOptions.includes(value.id)).length;
              return count < group.minSelect || count > group.maxSelect;
            });
            if (invalid) { setSelectionError(`${invalid.name}: chọn từ ${invalid.minSelect} đến ${invalid.maxSelect}.`); return; }
            const optionDescription = groups.flatMap(group => group.values.filter(value => selectedOptions.includes(value.id)).map(value => `${group.name}: ${value.name}`)).join(', ');
            const line = { productId: pickProduct.id, variantId: variant.id, productName: pickProduct.name, variantName: variant.name, unitPrice: variant.price, notes: '', optionIds: selectedOptions, optionDescription, quantity: 1 };
            // Store's addLine merges by variant and note only; append to preserve distinct options.
            usePosCart.setState(state => ({ lines: [...state.lines, line] }));
            setPickProduct(null);
          }}>Thêm vào đơn</button>
          </div>
        </Modal>
      )}
    </>
  );
}
import { tableStatusLabel } from '../../utils/labels';
