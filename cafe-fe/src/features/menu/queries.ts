import { useEffect, useState } from 'react';
import { keepPreviousData, queryOptions, useQueries, useQuery } from '@tanstack/react-query';
import { menuService } from '../../services/menu.service';
import type { ProductFilters } from '../../types/menu';
import { useCart } from '../../stores/cart';
import { useCustomerSession } from '../../stores/customerSession';
import { estimateCart, estimateLine } from './estimate';
import { quoteItems, useQuote } from './quote';

const defaults = { staleTime: 30_000, retry: false, networkMode: 'always' } as const;
export function useCategories() {
  return useQuery({ ...defaults, queryKey: ['menu', 'categories'], queryFn: ({ signal }) => menuService.categories(signal) });
}
function useDebounced<T>(value: T, delay: number) {
  const [settled, setSettled] = useState(value);
  useEffect(() => {
    const timer = window.setTimeout(() => setSettled(value), delay);
    return () => clearTimeout(timer);
  }, [value, delay]);
  return settled;
}
export function useProducts(filters: ProductFilters) {
  const q = useDebounced(filters.q, 300);
  const params = { ...filters, q };
  return useQuery({ ...defaults, queryKey: ['menu', 'products', params], placeholderData: keepPreviousData,
    queryFn: ({ signal }) => menuService.products(params, signal) });
}
function productQuery(id: number) {
  return queryOptions({ ...defaults, queryKey: ['menu', 'product', id],
    queryFn: ({ signal }) => menuService.product(id, signal) });
}
export function useProduct(id: number) {
  return useQuery(productQuery(id));
}
export function useCartPreview(channel?: 'TAKEAWAY' | 'DINE_IN', promotionCode?: string, points?: number) {
  const qrTable = useCustomerSession(state => state.qrTable);
  const cart = useCart(state => state.cartItems);
  const ids = [...new Set(cart.map(line => line.productId))];
  const queries = useQueries({ queries: ids.map(productQuery) });
  const byId = new Map(ids.map((id, index) => [id, queries[index]]));
  // Old cached/mock products lack optionGroups; live B5 responses always include it.
  const legacy = queries.length > 0 && !promotionCode && !points
    && queries.every(query => query.data?.optionGroups === undefined && !query.isPending);
  const quote = useQuote({ channel: channel ?? (qrTable ? 'DINE_IN' : 'TAKEAWAY'), items: quoteItems(cart), promotionCode, points }, cart.length > 0);
  const lines = cart.map((line, index) => {
    const query = byId.get(line.productId)!;
    const product = query.data;
    return { line, query, product, amount: query.isError ? null : quote.ready ? quote.data!.items[index]?.lineTotal ?? null
      : legacy ? estimateLine(line, product) : null };
  });
  return { lines, quantity: cart.reduce((sum, line) => sum + line.quantity, 0),
    quote, legacy, subtotal: quote.ready ? quote.data!.total : legacy ? estimateCart(lines.map(item => item.amount)) : null };
}
