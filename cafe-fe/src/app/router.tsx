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
import { CloseShiftPage } from '../pages/pos/CloseShiftPage';
import { InvoicesPage } from '../pages/pos/InvoicesPage';
import { KitchenPage } from '../pages/pos/KitchenPage';
import { LoginPage } from '../pages/pos/LoginPage';
import { MyShiftPage } from '../pages/pos/MyShiftPage';
import { OpenShiftPage } from '../pages/pos/OpenShiftPage';
import { PosMainPage } from '../pages/pos/PosMainPage';
import { PosOrdersPage } from '../pages/pos/PosOrdersPage';
import { PosPayPage } from '../pages/pos/PosPayPage';
import { SplitBillPage } from '../pages/pos/SplitBillPage';
import { TablesPage } from '../pages/pos/TablesPage';
import { StatusPage } from '../pages/StatusPages';
import { AdminLayout, PosLayout } from '../layouts/StaffLayouts';
import { CustomerLayout } from '../layouts/CustomerLayout';
import { StaffGuard } from './guards';
import { adminPages, type StaffPage } from './navigation';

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
        <Route path="/pos" element={<StaffGuard permission="ORDER_CREATE"><PosMainPage /></StaffGuard>} />
        <Route path="/pos/open-shift" element={<StaffGuard permission="CASH_SHIFT"><OpenShiftPage /></StaffGuard>} />
        <Route path="/pos/pay/:id" element={<StaffGuard permission="ORDER_PAYMENT"><PosPayPage /></StaffGuard>} />
        <Route path="/pos/split/:id" element={<StaffGuard permission="ORDER_CREATE"><SplitBillPage /></StaffGuard>} />
        <Route path="/pos/tables" element={<StaffGuard permission="ORDER_CREATE"><TablesPage /></StaffGuard>} />
        <Route path="/pos/orders" element={<StaffGuard permission="ORDER_CREATE"><PosOrdersPage /></StaffGuard>} />
        <Route path="/pos/orders/:id" element={<StaffGuard permission="ORDER_CREATE"><PosOrdersPage /></StaffGuard>} />
        <Route path="/pos/kitchen" element={<StaffGuard permission="KITCHEN_UPDATE"><KitchenPage /></StaffGuard>} />
        <Route path="/pos/invoices" element={<StaffGuard permission="ORDER_PAYMENT"><InvoicesPage /></StaffGuard>} />
        <Route path="/pos/close-shift" element={<StaffGuard permission="CASH_SHIFT"><CloseShiftPage /></StaffGuard>} />
        <Route path="me" element={<MyShiftPage />} />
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
