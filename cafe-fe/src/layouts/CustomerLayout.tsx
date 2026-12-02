import { NavLink, Outlet } from 'react-router';
import { customerNav } from '../app/navigation';

export function CustomerLayout() {
  return <div className="pb-[var(--bottom-nav-height)]">
    <Outlet />
    <nav aria-label="Không gian khách hàng" className="fixed inset-x-0 bottom-0 z-30 flex justify-evenly bg-[var(--color-card)] border-t border-[var(--color-border)]">
      {customerNav.map(({ path, label }) => <NavLink end key={path} to={path}
        className="flex items-center justify-center flex-1 min-h-[var(--bottom-nav-height)] text-sm font-semibold border-t-2 border-transparent aria-[current=page]:border-[var(--color-accent)] aria-[current=page]:text-[var(--color-accent)]">
        {label}
      </NavLink>)}
    </nav>
  </div>;
}
