import { useQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { publicOrderService } from '../../services/publicOrder.service';
import { useCustomerSession } from '../../stores/customerSession';
import type { CartLine, CartQuoteRequest, MenuProduct } from '../../types/menu';

export function quoteItems(lines: CartLine[]) {
  return lines.map(line => ({
    variantId: line.variantId, quantity: line.quantity,
    optionValueIds: line.optionIds, note: line.notes || undefined,
  }));
}

export function optionsValid(product: MenuProduct, ids: number[]) {
  return (product.optionGroups ?? []).every(group => {
    const selected = group.values.filter(value => ids.includes(value.id));
    return selected.length >= Math.max(group.minSelect, group.required ? 1 : 0)
      && selected.length <= group.maxSelect && selected.every(value => value.available);
  });
}

/** Debounce the entire payload; consuming signal aborts obsolete requests. */
export function useQuote(request: CartQuoteRequest, enabled = true) {
  const identity = useCustomerSession(state => state.session?.customer.id);
  const serialized = JSON.stringify(request);
  const [settled, setSettled] = useState('');
  useEffect(() => {
    const timer = window.setTimeout(() => setSettled(serialized), 300);
    return () => window.clearTimeout(timer);
  }, [serialized]);
  const current = serialized === settled;
  const query = useQuery({
    queryKey: ['public-quote', identity, serialized],
    queryFn: ({ signal }) => publicOrderService.quote(JSON.parse(serialized) as CartQuoteRequest, signal),
    enabled: enabled && current && request.items.length > 0,
    retry: false, staleTime: 0,
  });
  return { ...query, calculating: enabled && (!current || query.isPending || query.isFetching),
    ready: enabled && current && query.isSuccess && !query.isFetching };
}
