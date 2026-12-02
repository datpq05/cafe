import { Coffee, Gift, Home, ReceiptText, User, type LucideIcon } from 'lucide-react';
import { NavLink, Outlet } from 'react-router';
import { customerNav } from '../app/navigation';

const customerNavIcons: Record<string, LucideIcon> = {
  '/': Home,
  '/menu': Coffee,
  '/orders': ReceiptText,
  '/loyalty': Gift,
  '/profile': User,
};

/** Khung khách theo CustNav.dc.html: thanh dưới 5 mục, mục đang mở chữ cam và gạch trên 3px. */
export function CustomerLayout() {
  return <div className="ui min-h-dvh pb-[var(--bottom-nav-height)]">
    <Outlet />
    <nav aria-label="Không gian khách hàng" className="fixed inset-x-0 bottom-0 z-30 bg-[var(--color-card)] border-t border-[var(--color-border)] pb-[env(safe-area-inset-bottom)]">
      <div className="mx-auto grid max-w-[480px] grid-cols-5">
        {customerNav.map(({ path, label }) => {
          const Icon = customerNavIcons[path];
          return <NavLink end key={path} to={path}
            className="flex flex-col items-center justify-center gap-1 min-h-[var(--bottom-nav-height)] px-1 py-1.5 text-[11.5px] font-bold leading-tight text-[var(--color-text-muted)] border-t-[3px] border-transparent aria-[current=page]:border-[var(--color-accent)] aria-[current=page]:text-[var(--color-accent)]">
            {Icon && <Icon size={20} strokeWidth={2} aria-hidden="true" />}
            <span>{label}</span>
          </NavLink>;
        })}
      </div>
    </nav>
  </div>;
}
