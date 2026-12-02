import { Navigate, Outlet, useLocation } from 'react-router';
import { useSession } from '../stores/session';
import { StatusPage } from '../pages/StatusPages';
import type { ReactNode } from 'react';

export function StaffGuard({ permission, children }: { permission?: string; children?: ReactNode }) {
  const session = useSession(state => state.session);
  const { pathname, search, hash } = useLocation();
  if (!session) return <Navigate replace to={`/pos/login?returnTo=${encodeURIComponent(pathname + search + hash)}`} />;
  if (permission && !session.employee.permissions.includes(permission)) return <StatusPage forbidden />;
  return children ?? <Outlet />;
}
