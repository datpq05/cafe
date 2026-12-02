import { useEffect, useState } from 'react';
import { keepPreviousData, queryOptions, useQueries, useQuery } from '@tanstack/react-query';
import { menuService } from '../../services/menu.service';
import type { ProductFilters } from '../../types/menu';
import { useCart } from '../../stores/cart';
import { estimateCart, estimateLine } from './estimate';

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
export function useCartPreview() {
  const cart = useCart(state => state.cartItems);
  const ids = [...new Set(cart.map(line => line.productId))];
  const queries = useQueries({ queries: ids.map(productQuery) });
  const byId = new Map(ids.map((id, index) => [id, queries[index]]));
  const lines = cart.map(line => {
    const query = byId.get(line.productId)!;
    const product = query.data;
    return { line, query, product, amount: query.isError ? null : estimateLine(line, product) };
  });
  return { lines, quantity: cart.reduce((sum, line) => sum + line.quantity, 0),
    subtotal: estimateCart(lines.map(item => item.amount)) };
}
