import type { QueryClient } from '@tanstack/react-query';
import { useCustomerSession } from '../stores/customerSession';
import { useSession } from '../stores/session';

/** Cancel before removal so late responses cannot repopulate an ended session. */
export function bindPrivateCache(client: QueryClient) {
  const clear = (prefixes: string[]) => {
    for (const prefix of prefixes) {
      const filter = { predicate: (query: { queryKey: readonly unknown[] }) =>
        typeof query.queryKey[0] === 'string' && query.queryKey[0].startsWith(prefix) };
      void client.cancelQueries(filter);
      client.removeQueries(filter);
    }
  };
  const customer = useCustomerSession.subscribe((next, prev) => {
    if (next.session?.accessToken !== prev.session?.accessToken) {
      clear(['customer-', 'public-order', 'public-quote']);
    }
  });
  const staff = useSession.subscribe((next, prev) => {
    if (next.session?.accessToken !== prev.session?.accessToken) clear(['me-', 'pos-', 'admin-', 'inventory-']);
  });
  return () => { customer(); staff(); };
}
