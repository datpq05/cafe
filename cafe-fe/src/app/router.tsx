import { createRoutesFromElements, Route, useRoutes } from 'react-router';
import { SessionExpiryListener } from './SessionExpiryListener';
import {
  AdminCategoriesPage,
  AdminOptionsPage,
  AdminProductsPage,
  AdminRecipesPage,
} from '../pages/admin/AdminCatalogPages';
import { AdminCustomersPage, AdminPromotionsPage } from '../pages/admin/AdminCrmPages';
import { AdminDashboardPage } from '../pages/admin/AdminDashboardPage';
import {
  AdminAuditLogsPage,
  AdminCashbookPage,
  AdminCashShiftsPage,
  AdminEInvoicesPage,
  AdminSettingsPage,
} from '../pages/admin/AdminFinanceSystemPages';
import {
  AdminAttendancePage,
  AdminEmployeesPage,
  AdminPayrollPage,
  AdminRolesPage,
  AdminShiftsPage,
} from '../pages/admin/AdminHrPages';
import {
  AdminInventoryPage,
  AdminReceiptsPage,
  AdminStocktakesPage,
  AdminSuppliersPage,
  AdminWastePage,
} from '../pages/admin/AdminInventoryPages';
import { AdminOrdersPage } from '../pages/admin/AdminOrdersPage';
import {
  AdminProductsReportPage,
  AdminProfitReportPage,
  AdminSalesReportPage,
} from '../pages/admin/AdminReportsPages';
import { CheckoutPage } from '../pages/customer/CheckoutPage';
import { CustomerLoginPage } from '../pages/customer/CustomerLoginPage';
import { ActivatePage } from '../pages/customer/ActivatePage';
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
import { QueueBoardPage } from '../pages/pos/QueueBoardPage';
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

const routes = createRoutesFromElements(<>
    <Route path="/pos/login" element={<LoginPage />} />
    <Route element={<CustomerLayout />}>
      <Route index element={<HomePage />} />
      <Route path="menu" element={<MenuPage />}>
        <Route path=":id" element={<ProductPage />} />
      </Route>
      <Route path="t/:qrToken" element={<QrTablePage />} />
      <Route path="cart" element={<main className="ph"><div className="scr"><h1>Giỏ hàng</h1><CartContents /></div></main>} />
      <Route path="checkout" element={<CheckoutPage />} />
      <Route path="pay/:guestToken" element={<PayPage />} />
      <Route path="pay/return" element={<PayReturnPage />} />
      <Route path="payment-result" element={<PayReturnPage />} />
      <Route path="orders/:guestToken" element={<OrderTrackingPage />} />
      <Route path="orders" element={<OrderHistoryPage />} />
      <Route path="queue" element={<QueuePage />} />
      <Route path="login" element={<CustomerLoginPage />} />
      <Route path="activate" element={<ActivatePage />} />
      <Route path="loyalty" element={<LoyaltyPage />} />
      <Route path="profile" element={<ProfilePage />} />
      <Route path="favorites" element={<FavoritesPage />} />
      <Route path="notifications" element={<NotificationsPage />} />
    </Route>
    <Route path="queue-board" element={<QueueBoardPage />} />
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
        <Route path="/admin" element={<StaffGuard permission="SHIFT_MANAGE"><AdminDashboardPage /></StaffGuard>} />
        <Route path="/admin/dashboard" element={<StaffGuard permission="SHIFT_MANAGE"><AdminDashboardPage /></StaffGuard>} />
        <Route path="/admin/orders" element={<StaffGuard permission="ORDER_CREATE"><AdminOrdersPage /></StaffGuard>} />
        <Route path="/admin/customers" element={<StaffGuard permission="PRODUCT_MANAGE"><AdminCustomersPage /></StaffGuard>} />
        <Route path="/admin/products" element={<StaffGuard permission="PRODUCT_MANAGE"><AdminProductsPage /></StaffGuard>} />
        <Route path="/admin/products/:id" element={<StaffGuard permission="PRODUCT_MANAGE"><AdminProductsPage /></StaffGuard>} />
        <Route path="/admin/categories" element={<StaffGuard permission="PRODUCT_MANAGE"><AdminCategoriesPage /></StaffGuard>} />
        <Route path="/admin/options" element={<StaffGuard permission="PRODUCT_MANAGE"><AdminOptionsPage /></StaffGuard>} />
        <Route path="/admin/recipes" element={<StaffGuard permission="PRODUCT_MANAGE"><AdminRecipesPage /></StaffGuard>} />
        <Route path="/admin/promotions" element={<StaffGuard permission="PRODUCT_MANAGE"><AdminPromotionsPage /></StaffGuard>} />
        <Route path="/admin/inventory" element={<StaffGuard permission="STOCK_MANAGE"><AdminInventoryPage /></StaffGuard>} />
        <Route path="/admin/receipts" element={<StaffGuard permission="STOCK_MANAGE"><AdminReceiptsPage /></StaffGuard>} />
        <Route path="/admin/stocktakes" element={<StaffGuard permission="STOCK_MANAGE"><AdminStocktakesPage /></StaffGuard>} />
        <Route path="/admin/waste" element={<StaffGuard permission="STOCK_MANAGE"><AdminWastePage /></StaffGuard>} />
        <Route path="/admin/suppliers" element={<StaffGuard permission="STOCK_MANAGE"><AdminSuppliersPage /></StaffGuard>} />
        <Route path="/admin/employees" element={<StaffGuard permission="USER_MANAGE"><AdminEmployeesPage /></StaffGuard>} />
        <Route path="/admin/shifts" element={<StaffGuard permission="SHIFT_MANAGE"><AdminShiftsPage /></StaffGuard>} />
        <Route path="/admin/attendance" element={<StaffGuard permission="SHIFT_MANAGE"><AdminAttendancePage /></StaffGuard>} />
        <Route path="/admin/payroll" element={<StaffGuard permission="PAYROLL_VIEW"><AdminPayrollPage /></StaffGuard>} />
        <Route path="/admin/roles" element={<StaffGuard permission="USER_MANAGE"><AdminRolesPage /></StaffGuard>} />
        <Route path="/admin/reports" element={<StaffGuard permission="REPORT_VIEW"><AdminSalesReportPage /></StaffGuard>} />
        <Route path="/admin/reports/sales" element={<StaffGuard permission="REPORT_VIEW"><AdminSalesReportPage /></StaffGuard>} />
        <Route path="/admin/reports/profit" element={<StaffGuard permission="REPORT_VIEW"><AdminProfitReportPage /></StaffGuard>} />
        <Route path="/admin/reports/products" element={<StaffGuard permission="REPORT_VIEW"><AdminProductsReportPage /></StaffGuard>} />
        <Route path="/admin/cashbook" element={<StaffGuard permission="REPORT_VIEW"><AdminCashbookPage /></StaffGuard>} />
        <Route path="/admin/cash-shifts" element={<StaffGuard permission="CASH_APPROVE"><AdminCashShiftsPage /></StaffGuard>} />
        <Route path="/admin/einvoices" element={<StaffGuard permission="REPORT_VIEW"><AdminEInvoicesPage /></StaffGuard>} />
        <Route path="/admin/audit-logs" element={<StaffGuard permission="REPORT_VIEW"><AdminAuditLogsPage /></StaffGuard>} />
        <Route path="/admin/settings" element={<StaffGuard permission="USER_MANAGE"><AdminSettingsPage /></StaffGuard>} />
      </Route>
    </Route>
    {import.meta.env.DEV && <Route path="dev/ui" element={<DevUiPage />} />}
    <Route path="*" element={<StatusPage />} />
</>);

export function AppRoutes() {
  const content = useRoutes(routes);
  return <><SessionExpiryListener />{content}</>;
}
