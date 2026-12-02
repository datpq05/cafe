import { NavLink, Outlet } from 'react-router';
import { customerNav } from '../app/navigation';

/** Khung khách theo CustNav.dc.html: thanh dưới 5 mục, mục đang mở chữ cam và gạch trên 3px. */
export function CustomerLayout() {
  return <div className="ui min-h-dvh pb-[var(--bottom-nav-height)]">
    <Outlet />
    <nav aria-label="Không gian khách hàng" className="fixed inset-x-0 bottom-0 z-30 bg-[var(--color-card)] border-t border-[var(--color-border)] pb-[env(safe-area-inset-bottom)]">
      <div className="mx-auto grid max-w-[480px] grid-cols-5">
        {customerNav.map(({ path, label }) => <NavLink end key={path} to={path}
          className="flex items-center justify-center min-h-[var(--bottom-nav-height)] text-[12px] font-bold text-[var(--color-text-muted)] border-t-[3px] border-transparent aria-[current=page]:border-[var(--color-accent)] aria-[current=page]:text-[var(--color-accent)]">
          {label}
        </NavLink>)}
      </div>
    </nav>
  </div>;
}
