import { Link, NavLink, Outlet } from 'react-router';
import { adminPages, posPages, type StaffPage } from '../app/navigation';
import { useSession } from '../stores/session';
import { Button } from '../components/ui';

function useVisible(pages: StaffPage[]) {
  const session = useSession(state => state.session);
  return pages.filter(item => session?.employee.permissions.includes(item.permission));
}
function StaffLinks({ pages }: { pages: StaffPage[] }) {
  return pages.map(item => <NavLink key={item.path} end to={item.path}
    className="inline-flex min-h-[var(--touch-target-min)] items-center px-3 rounded-[var(--radius-nav)] aria-[current=page]:bg-[var(--color-accent)]">
    {item.label}
  </NavLink>);
}
function Account() {
  const { session, logout } = useSession();
  return <><Link className="inline-flex min-h-11 items-center" to="/me">{session?.employee.fullName}</Link>
    <Button onClick={logout}>Đăng xuất</Button></>;
}
export function PosLayout() {
  const pages = useVisible(posPages);
  const admin = useVisible(adminPages);
  return <><header className="flex flex-wrap items-center gap-3 px-6 py-2 min-h-[var(--topbar-height)] bg-[var(--color-dark)] text-[var(--color-text-on-dark)]">
    <span className="font-serif font-bold tracking-widest">ARTISAN</span>
    <nav aria-label="Quầy bán hàng" className="flex flex-1 flex-wrap"><StaffLinks pages={pages} /></nav>
    <Account />{admin.length > 0 && <Link className="py-3 underline" to={admin[0].path}>Quản trị</Link>}
  </header><main><Outlet /></main></>;
}
export function AdminLayout() {
  const pages = useVisible(adminPages);
  const pos = useVisible(posPages);
  return <div className="min-h-screen md:flex">
    <aside className="md:w-[var(--sidebar-width)] p-4 bg-[var(--color-dark)] text-[var(--color-text-on-dark)]">
      <span className="font-serif font-bold tracking-widest">ARTISAN</span>
      <nav aria-label="Quản trị" className="my-4 grid gap-2">
        {Array.from(new Set(pages.map(item => item.group))).map(group => <div key={group} className="grid">
          <h2 className="text-sm text-[var(--color-text-on-dark-muted)]">{group}</h2>
          <StaffLinks pages={pages.filter(item => item.group === group)} />
        </div>)}
        {pos.length > 0 && <Link className="py-3 underline" to={pos[0].path}>Màn bán hàng</Link>}
      </nav><div className="grid gap-2"><Account /></div>
    </aside><main className="flex-1"><Outlet /></main>
  </div>;
}
