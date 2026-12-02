import { create } from 'zustand';
import type { OrderChannel } from '../types/customer';
import { createIdempotencyKey } from '../utils/idempotency';

export interface PosDraftLine {
  productId: number;
  variantId: number;
  productName: string;
  variantName: string;
  unitPrice: number;
  quantity: number;
  notes: string;
  optionIds: number[];
}

interface PosCartState {
  channel: OrderChannel;
  tableId: number | null;
  note: string;
  lines: PosDraftLine[];
  idempotencyKey: string;
  setChannel: (channel: OrderChannel) => void;
  setTableId: (tableId: number | null) => void;
  setNote: (note: string) => void;
  addLine: (line: Omit<PosDraftLine, 'quantity'> & { quantity?: number }) => void;
  setQuantity: (index: number, quantity: number) => void;
  clear: () => void;
}

export const usePosCart = create<PosCartState>((set) => ({
  channel: 'DINE_IN',
  tableId: null,
  note: '',
  lines: [],
  idempotencyKey: createIdempotencyKey(),
  setChannel: (channel) => set((s) => ({ channel, tableId: channel === 'TAKEAWAY' ? null : s.tableId })),
  setTableId: (tableId) => set({ tableId }),
  setNote: (note) => set({ note }),
  addLine: (line) => set((state) => {
    const qty = line.quantity ?? 1;
    const idx = state.lines.findIndex(
      (l) => l.variantId === line.variantId && l.notes === line.notes,
    );
    if (idx === -1) {
      return { lines: [...state.lines, { ...line, quantity: qty }] };
    }
    return {
      lines: state.lines.map((l, i) => (i === idx ? { ...l, quantity: l.quantity + qty } : l)),
    };
  }),
  setQuantity: (index, quantity) => set((state) => {
    if (quantity <= 0) {
      return { lines: state.lines.filter((_, i) => i !== index) };
    }
    return {
      lines: state.lines.map((l, i) => (i === index ? { ...l, quantity } : l)),
    };
  }),
  clear: () => set({ lines: [], note: '', tableId: null, idempotencyKey: createIdempotencyKey() }),
}));
