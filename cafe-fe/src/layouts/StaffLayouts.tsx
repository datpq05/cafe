import { useEffect, useRef, useState } from 'react';
import { ChevronDown } from 'lucide-react';
import { Link, Outlet, useLocation } from 'react-router';
import { adminPages, posPages, type StaffPage } from '../app/navigation';
import { useSession } from '../stores/session';

const ADMIN_NAV_COLLAPSED_KEY = 'artisan-admin-nav-collapsed';

function readCollapsedGroups(): Set<string> {
  try {
    const raw = window.localStorage.getItem(ADMIN_NAV_COLLAPSED_KEY);
    if (!raw) return new Set();
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? new Set(parsed.filter((item): item is string => typeof item === 'string')) : new Set();
  } catch {
    return new Set();
  }
}

function writeCollapsedGroups(groups: Set<string>) {
  try {
    window.localStorage.setItem(ADMIN_NAV_COLLAPSED_KEY, JSON.stringify(Array.from(groups)));
  } catch {
    // Bỏ qua khi storage bị chặn hoặc đầy.
  }
}

function useVisible(pages: StaffPage[]) {
  const session = useSession(state => state.session);
  return pages.filter(item => session?.employee.permissions.includes(item.permission));
}

/** Mục đang mở: khớp đúng route, route phụ (vd. /admin/products/12) hoặc route gộp chung mục. */
function isActive(item: StaffPage, pathname: string, root: string) {
  if (pathname === item.path || item.also?.includes(pathname)) return true;
  if (item.path === root) return false;
  return pathname.startsWith(item.path + '/');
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

/** Khung quản trị theo AdminNav.dc.html: sidebar tối 224px cuộn độc lập, nhóm thu gọn được, mục đang mở nền cam. */
export function AdminLayout() {
  const { pathname } = useLocation();
  const pages = useVisible(adminPages);
  const pos = useVisible(posPages);
  const groups = Array.from(new Set(pages.map(item => item.group)));
  const activeGroup = pages.find(item => isActive(item, pathname, '/admin'))?.group;
  const [collapsedGroups, setCollapsedGroups] = useState<Set<string>>(() => {
    const saved = readCollapsedGroups();
    if (activeGroup) saved.delete(activeGroup);
    return saved;
  });
  const [prevPathname, setPrevPathname] = useState(pathname);
  const navRef = useRef<HTMLElement>(null);

  if (pathname !== prevPathname) {
    setPrevPathname(pathname);
    if (activeGroup && collapsedGroups.has(activeGroup)) {
      const next = new Set(collapsedGroups);
      next.delete(activeGroup);
      setCollapsedGroups(next);
    }
  }

  useEffect(() => {
    writeCollapsedGroups(collapsedGroups);
  }, [collapsedGroups]);

  useEffect(() => {
    const activeEl = navRef.current?.querySelector<HTMLElement>('[aria-current="page"]');
    if (activeEl && typeof activeEl.scrollIntoView === 'function') {
      activeEl.scrollIntoView({ block: 'nearest' });
    }
  }, [pathname]);

  function toggleGroup(group: string) {
    setCollapsedGroups(prev => {
      const next = new Set(prev);
      if (next.has(group)) next.delete(group);
      else next.add(group);
      return next;
    });
  }

  const link = (key: string, to: string, label: string, active: boolean) =>
    <Link key={key} to={to} aria-current={active ? 'page' : undefined}
      className={`flex min-h-[34px] items-center rounded-[var(--radius-nav)] px-2.5 py-1 text-[13.5px] font-medium ${active ? 'bg-[var(--color-accent)]' : 'hover:bg-white/10'}`}>
      {label}
    </Link>;

  return <div className="ui app">
    <aside className="nav flex flex-col gap-3 px-3 py-4 text-[var(--color-text-on-dark)]">
      <Link to="/admin" className="serif shrink-0 px-2.5 text-[21px] font-bold tracking-[3px]">ARTISAN</Link>
      <nav ref={navRef} aria-label="Quản trị" className="nav-scroll flex flex-1 min-h-0 flex-col gap-2 overflow-y-auto pr-1">
        {groups.map(group => {
          const collapsed = collapsedGroups.has(group);
          const groupItems = pages.filter(item => item.group === group);
          return <div key={group} className="flex flex-col gap-0.5">
            <button
              type="button"
              aria-expanded={!collapsed}
              onClick={() => toggleGroup(group)}
              className="flex w-full items-center justify-between rounded-[var(--radius-sm)] px-2.5 py-1 text-left text-[12px] font-medium text-[var(--color-text-on-dark-muted)] hover:bg-white/5 hover:text-[var(--color-text-on-dark)]"
            >
              <span>{group}</span>
              <ChevronDown
                size={14}
                aria-hidden="true"
                className={`transition-transform duration-150 ${collapsed ? '-rotate-90' : ''}`}
              />
            </button>
            {!collapsed && groupItems.flatMap((item, i) => {
              const items = [link(item.path, item.path, item.label, isActive(item, pathname, '/admin'))];
              // Canvas đặt "Màn bán hàng" ngay sau "Tổng quan" trong nhóm Điều hành.
              if (group === 'Điều hành' && i === 0 && pos.length > 0) items.push(link('pos', pos[0].path, 'Màn bán hàng', false));
              return items;
            })}
          </div>;
        })}
      </nav>
      <div className="mt-auto flex shrink-0 flex-wrap items-center gap-2 border-t border-white/15 px-2.5 pt-3"><Account /></div>
    </aside>
    <main className="main"><Outlet /></main>
  </div>;
}
