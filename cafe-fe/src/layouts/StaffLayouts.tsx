import { Link, Outlet, useLocation } from 'react-router';
import { adminPages, posPages, type StaffPage } from '../app/navigation';
import { useSession } from '../stores/session';

function useVisible(pages: StaffPage[]) {
  const session = useSession(state => state.session);
  return pages.filter(item => session?.employee.permissions.includes(item.permission));
}

/** Mục đang mở: khớp đúng route, route phụ (vd. /admin/products/12) hoặc route gộp chung mục. */
function isActive(item: StaffPage, pathname: string, root: string) {
  if (pathname === item.path || item.also?.includes(pathname)) return true;
  if (item.path === root) return false;
  return pathname.startsWith(item.path + '/') || !!item.also?.some(p => pathname.startsWith(p + '/'));
}

function Account() {
  const { session, logout } = useSession();
  return <>
    <Link className="sm inline-flex min-h-[var(--touch-target-min)] items-center" to="/me">{session?.employee.fullName}</Link>
    <button type="button" className="btn s" onClick={logout}>Đăng xuất</button>
  </>;
}

/** Thanh quầy theo PosBar.dc.html. */
export function PosLayout() {
  const { pathname } = useLocation();
  const pages = useVisible(posPages);
  const admin = useVisible(adminPages);
  return <div className="ui pos">
    <header className="flex flex-wrap items-center gap-x-[18px] gap-y-1.5 px-6 py-2 min-h-[var(--topbar-height)] bg-[var(--color-dark)] text-[var(--color-text-on-dark)]">
      <Link to="/pos" className="serif text-[20px] font-bold tracking-[3px]">ARTISAN</Link>
      <nav aria-label="Quầy bán hàng" className="row g4 grow">
        {pages.map(item => {
          const active = isActive(item, pathname, '/pos');
          return <Link key={item.path} to={item.path} aria-current={active ? 'page' : undefined}
            className={`inline-flex min-h-[var(--touch-target-min)] items-center rounded-full px-3.5 font-semibold ${active ? 'bg-[var(--color-accent)]' : ''}`}>
            {item.label}
          </Link>;
        })}
      </nav>
      <div className="row">
        <Account />
        {admin.length > 0 && <Link className="btn s" to={admin[0].path}>Quản trị</Link>}
      </div>
    </header>
    <main className="body"><Outlet /></main>
  </div>;
}

/** Khung quản trị theo AdminNav.dc.html: sidebar tối 224px, nhóm mục, mục đang mở nền cam. */
export function AdminLayout() {
  const { pathname } = useLocation();
  const pages = useVisible(adminPages);
  const pos = useVisible(posPages);
  const groups = Array.from(new Set(pages.map(item => item.group)));
  const link = (key: string, to: string, label: string, active: boolean) =>
    <Link key={key} to={to} aria-current={active ? 'page' : undefined}
      className={`flex min-h-9 items-center rounded-[var(--radius-nav)] px-2.5 text-[13.5px] font-medium ${active ? 'bg-[var(--color-accent)]' : 'hover:bg-white/10'}`}>
      {label}
    </Link>;
  return <div className="ui app">
    <aside className="nav flex flex-col gap-2 px-3.5 py-5 text-[var(--color-text-on-dark)]">
      <Link to="/admin" className="serif px-2.5 text-[21px] font-bold tracking-[3px]">ARTISAN</Link>
      <nav aria-label="Quản trị" className="flex flex-col gap-2">
        {groups.map(group => <div key={group}>
          <h2 className="px-2.5 py-[3px] text-[12px] font-normal text-[var(--color-text-on-dark-muted)]">{group}</h2>
          {pages.filter(item => item.group === group).flatMap((item, i) => {
            const items = [link(item.path, item.path, item.label, isActive(item, pathname, '/admin'))];
            // Canvas đặt "Màn bán hàng" ngay sau "Tổng quan" trong nhóm Điều hành.
            if (group === 'Điều hành' && i === 0 && pos.length > 0) items.push(link('pos', pos[0].path, 'Màn bán hàng', false));
            return items;
          })}
        </div>)}
      </nav>
      <div className="mt-auto flex flex-wrap items-center gap-2 border-t border-white/15 px-2.5 pt-3"><Account /></div>
    </aside>
    <main className="main"><Outlet /></main>
  </div>;
}
