import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { useLayoutEffect, useState, type ReactNode } from 'react';
import { bindPrivateCache } from './privateCache';

export function Providers({ children }: { children: ReactNode }) {
  const [client] = useState(() => new QueryClient());
  useLayoutEffect(() => bindPrivateCache(client), [client]);
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}
