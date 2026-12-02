import { createRoutesFromElements, Route, useRoutes } from 'react-router';
import { SessionExpiryListener } from './SessionExpiryListener';
import { CheckoutPage } from '../pages/customer/CheckoutPage';
import { CustomerLoginPage } from '../pages/customer/CustomerLoginPage';
import { FavoritesPage } from '../pages/customer/FavoritesPage';
import { HomePage } from '../pages/customer/HomePage';
import { LoyaltyPage } from '../pages/customer/LoyaltyPage';
import { MenuPage } from '../pages/customer/MenuPage';
import { NotificationsPage } from '../pages/customer/NotificationsPage';
import { OrderHistoryPage } from '../pages/customer/OrderHistoryPage';
import { OrderTrackingPage } from '../pages/customer/OrderTrackingPage';
import { PayPage } from '../pages/customer/PayPage';
import { PayReturnPage } from '../pages/customer/PayReturnPage';
import { ProductPage } from '../pages/customer/ProductPage';
import { ProfilePage } from '../pages/customer/ProfilePage';
import { QrTablePage } from '../pages/customer/QrTablePage';
import { QueuePage } from '../pages/customer/QueuePage';
import { CartContents } from '../features/menu/CartContents';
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
      <Route index element={<HomePage />} />
      <Route path="menu" element={<MenuPage />}>
        <Route path=":id" element={<ProductPage />} />
      </Route>
      <Route path="t/:qrToken" element={<QrTablePage />} />
      <Route path="cart" element={<main className="mx-auto grid max-w-lg gap-4 p-4"><h1>Giỏ hàng</h1><CartContents /></main>} />
      <Route path="checkout" element={<CheckoutPage />} />
      <Route path="pay/:guestToken" element={<PayPage />} />
      <Route path="pay/return" element={<PayReturnPage />} />
      <Route path="payment-result" element={<PayReturnPage />} />
      <Route path="orders/:guestToken" element={<OrderTrackingPage />} />
      <Route path="orders" element={<OrderHistoryPage />} />
      <Route path="queue" element={<QueuePage />} />
      <Route path="login" element={<CustomerLoginPage />} />
      <Route path="loyalty" element={<LoyaltyPage />} />
      <Route path="profile" element={<ProfilePage />} />
      <Route path="favorites" element={<FavoritesPage />} />
      <Route path="notifications" element={<NotificationsPage />} />
    </Route>
    <Route path="queue-board" element={<QueuePage />} />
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
