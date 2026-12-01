import { createRoutesFromElements, Route, useRoutes } from 'react-router';
import { SessionExpiryListener } from './SessionExpiryListener';
import { App } from '../App';
import { DevUiPage } from '../pages/DevUiPage';
import { LoginPage } from '../pages/pos/LoginPage';
import { StatusPage } from '../pages/StatusPages';
import { AdminLayout, PosLayout } from '../layouts/StaffLayouts';
import { CustomerLayout } from '../layouts/CustomerLayout';
import { StaffGuard } from './guards';
import { adminPages, posPages, type StaffPage } from './navigation';

function Section({ title }: { title: string }) {
  return <section className="grid gap-3 p-6"><h1>{title}</h1><p>Chức năng đang được phát triển.</p></section>;
}
function staffRoute({ path, label, permission }: Omit<StaffPage, 'group'>) {
  return <Route key={path} path={path} element={<StaffGuard permission={permission}><Section title={label} /></StaffGuard>} />;
}
const routes = createRoutesFromElements(<>
    <Route path="/pos/login" element={<LoginPage />} />
    <Route element={<CustomerLayout />}>
      <Route index element={<App />} />
      <Route path="menu" element={<App />} />
      {(['orders', 'loyalty', 'profile'] as const).map(tab =>
        <Route key={tab} path={tab} element={<App activeTab={tab} />} />)}
      {Object.entries({ login: 'Đăng nhập khách hàng', cart: 'Giỏ hàng',
        checkout: 'Thanh toán', favorites: 'Yêu thích', notifications: 'Thông báo', queue: 'Hàng chờ',
        'orders/:id': 'Chi tiết đơn hàng', 'menu/:id': 'Chi tiết món', 't/:qrToken': 'Gọi món tại bàn',
      }).map(([path, label]) => <Route key={path} path={path} element={<Section title={label} />} />)}
    </Route>
    <Route path="queue-board" element={<Section title="Bảng gọi số" />} />
    <Route element={<StaffGuard />}>
      <Route element={<PosLayout />}>
        {posPages.map(staffRoute)}
        {staffRoute({ path: '/pos/orders/:id', label: 'Chi tiết đơn hàng', permission: 'ORDER_CREATE' })}
        <Route path="me" element={<Section title="Thông tin nhân viên" />} />
      </Route>
      <Route element={<AdminLayout />}>
        {staffRoute({ path: '/admin/dashboard', label: 'Tổng quan', permission: 'SHIFT_MANAGE' })}
        {staffRoute({ path: '/admin/reports', label: 'Báo cáo', permission: 'REPORT_VIEW' })}
        {adminPages.map(staffRoute)}
      </Route>
    </Route>
    {import.meta.env.DEV && <Route path="dev/ui" element={<DevUiPage />} />}
    <Route path="*" element={<StatusPage />} />
</>);

export function AppRoutes() {
  const content = useRoutes(routes);
  return <><SessionExpiryListener />{content}</>;
}
