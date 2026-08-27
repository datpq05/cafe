# Coffee Shop Ordering & Management System

## 1. Tổng quan dự án

Xây dựng một hệ thống **Coffee Shop Ordering & Management** bao gồm:

- Customer Ordering Website
- Staff POS
- Kitchen/Bar Display
- Admin Dashboard
- Loyalty
- Promotion
- Inventory
- Recipe Management
- Employee & Shift Management
- Reports & Analytics

Mục tiêu là xây dựng một sản phẩm có giao diện và trải nghiệm đủ thực tế để có thể mở rộng thành hệ thống vận hành quán Cafe.

---

# 2. Đối tượng sử dụng

Hệ thống gồm 3 nhóm người dùng:

### Customer

Khách hàng sử dụng website để:

- Xem menu
- Xem chi tiết sản phẩm
- Đặt hàng
- Chọn dùng tại quán / mang đi
- Theo dõi hàng chờ
- Thanh toán
- Tích điểm
- Xem lịch sử mua hàng
- Quản lý tài khoản

### Staff

Nhân viên sử dụng POS để:

- Tạo đơn hàng
- Thanh toán
- Quản lý đơn hàng
- Chuyển order tới khu vực pha chế
- Cập nhật trạng thái món
- Quản lý bàn
- Xuất hóa đơn

### Admin / Owner

Chủ cửa hàng / quản trị viên:

- Quản lý menu
- Quản lý sản phẩm
- Quản lý danh mục
- Quản lý topping/options
- Quản lý đơn hàng
- Quản lý khách hàng
- Quản lý nhân viên
- Quản lý kho
- Quản lý công thức
- Quản lý khuyến mãi
- Xem báo cáo
- Xem thống kê
- Quản lý hệ thống

---

# 3. Công nghệ Frontend

Sử dụng:

- ReactJS
- TypeScript
- Vite
- Tailwind CSS
- React Router
- TanStack Query
- Zustand
- React Hook Form
- Zod
- Axios
- Lucide React

Frontend được thiết kế để có thể kết nối với:

- Spring Boot REST API
- WebSocket / STOMP
- Payment API
- Authentication server

---

# 4. Kiến trúc Frontend

Đề xuất cấu trúc:

```text
src/
├── app/
├── assets/
├── components/
├── features/
│   ├── auth/
│   ├── products/
│   ├── categories/
│   ├── orders/
│   ├── cart/
│   ├── payment/
│   ├── loyalty/
│   ├── customers/
│   ├── inventory/
│   ├── recipes/
│   ├── promotions/
│   ├── employees/
│   ├── shifts/
│   └── reports/
├── layouts/
│   ├── customer/
│   ├── staff/
│   └── admin/
├── pages/
│   ├── customer/
│   ├── staff/
│   └── admin/
├── services/
├── stores/
├── hooks/
├── types/
├── utils/
└── main.tsx
```

Nguyên tắc:

- Component có khả năng tái sử dụng.
- Tách business logic khỏi UI.
- Không hard-code business logic trong component.
- API được abstraction thông qua service.
- State được phân tách giữa client state và server state.
- TypeScript được sử dụng xuyên suốt dự án.

---

# 5. Customer Website

## 5.1 Trang chủ

Hiển thị:

- Logo
- Navigation
- Search
- Cart
- Login / Account
- Banner
- Promotion
- Category
- Best seller
- New products
- Recommended products
- Loyalty information
- Footer

---

# 6. Menu

Trang Menu:

- Danh sách sản phẩm
- Category filter
- Search
- Sort
- Filter theo giá
- Filter sản phẩm còn hàng
- Bestseller
- New product

Mỗi sản phẩm:

- Image
- Name
- Description
- Price
- Rating
- Status
- Badge
- Add to cart

Hỗ trợ:

- Grid view
- List view

---

# 7. Product Detail

Hiển thị:

- Product image
- Product name
- Description
- Price
- Size
- Topping
- Temperature
- Sugar level
- Ice level
- Quantity
- Note

Ví dụ:

### Size

- S
- M
- L

### Sugar

- 0%
- 30%
- 50%
- 70%
- 100%

### Ice

- No ice
- Less ice
- Normal
- Extra ice

### Topping

- Pearl
- Cheese foam
- Whipped cream
- Jelly

Giá phải được cập nhật realtime khi thay đổi option.

---

# 8. Cart

Giỏ hàng hiển thị:

- Product image
- Product name
- Variant
- Topping
- Quantity
- Price
- Remove
- Edit

Tính:

- Subtotal
- Discount
- Loyalty discount
- Tax
- Total

Hỗ trợ:

- Coupon
- Promotion code

Button:

- Continue shopping
- Checkout

---

# 9. Checkout

Checkout gồm 3 bước.

## Step 1 - Order Type

Khách chọn:

- Dine-in
- Takeaway

Nếu Dine-in:

- Chọn bàn

Nếu Takeaway:

- Thông tin nhận hàng nếu cần.

## Step 2 - Order Information

Hiển thị:

- Order items
- Customer
- Phone
- Note
- Estimated preparation time

## Step 3 - Payment

Hỗ trợ giao diện:

- Cash
- Bank transfer
- QR
- E-wallet
- Card

Nếu QR:

- QR Code
- Amount
- Countdown
- Payment status

---

# 10. Order Tracking

Sau khi đặt hàng, khách theo dõi:

```text
Order received
      ↓
Confirmed
      ↓
Preparing
      ↓
Ready
      ↓
Completed
```

Hiển thị:

- Order number
- Queue number
- Estimated time
- Order status
- Items
- Total
- Payment status

---

# 11. Queue

Trang hàng chờ:

```text
Now serving: #15

Your number: #18

People before you: 3

Estimated waiting time:
~10 minutes
```

Có thể:

- Theo dõi queue realtime
- Nhận notification khi order ready

---

# 12. Payment

Trang thanh toán:

- Order information
- Payment method
- Amount
- Payment status
- Countdown
- Success state
- Failed state
- Retry payment

Sau khi thanh toán:

```text
Payment successful

Order #A1024

+25 loyalty points
```

---

# 13. Loyalty

Trang Loyalty:

- Current points
- Point history
- Membership level
- Progress to next level
- Available rewards

Membership:

- Bronze
- Silver
- Gold
- Platinum

Reward:

- Voucher
- Discount
- Free drink
- Free topping

---

# 14. Order History

Hiển thị:

- Order ID
- Date
- Items
- Total
- Payment status
- Order status

Filter:

- All
- Completed
- Cancelled

Hỗ trợ:

- View detail
- Order again

---

# 15. Customer Profile

Thông tin:

- Avatar
- Name
- Phone
- Email
- Birthday
- Address
- Loyalty points
- Membership

Các chức năng:

- Personal information
- Order history
- Loyalty
- Saved payment methods
- Notifications
- Change password
- Logout

---

# 16. Favorites

Khách hàng có thể:

- Like sản phẩm
- Save sản phẩm
- Xem danh sách yêu thích
- Add favorite item vào cart

---

# 17. Notifications

Notification cho:

- Order confirmed
- Preparing
- Ready
- Payment successful
- Promotion
- Loyalty reward
- Voucher sắp hết hạn

---

# 18. Staff POS

POS được thiết kế Desktop-first và phù hợp với màn hình cảm ứng.

Layout:

```text
------------------------------------------------
| Categories | Products          | Current Order |
|             |                  |              |
| Coffee      | Latte            | Latte x2     |
| Tea         | Cappuccino       | Cake x1      |
| Cake        | Americano        |              |
| Snack       | Matcha           | Total        |
|             |                  | [PAYMENT]    |
------------------------------------------------
```

---

# 19. Staff - Tạo Order

Nhân viên có thể:

- Create order
- Select product
- Select size
- Select topping
- Change quantity
- Add note
- Select dine-in / takeaway
- Select table
- Apply discount
- Select customer
- Payment

---

# 20. Staff - Order Management

Thiết kế Kanban:

```text
NEW
 ↓
CONFIRMED
 ↓
PREPARING
 ↓
READY
 ↓
COMPLETED
```

Order card:

- Order number
- Customer
- Items
- Order type
- Table
- Time
- Payment status

Cho phép:

- Drag & drop
- Update status
- View detail
- Cancel order

---

# 21. Kitchen / Bar Display

Xây dựng Kitchen Display System / Bar Display System.

Ví dụ:

```text
ORDER #1024

2x Latte
1x Matcha Latte
1x Cheesecake

Note:
Less sugar

[START]
```

Sau khi hoàn thành:

```text
READY
```

Hỗ trợ:

- New order notification
- Timer
- Priority
- Overdue indicator

---

# 22. Staff - Invoice

Nhân viên có thể:

- Preview invoice
- Print invoice
- Download PDF
- Send invoice
- Reprint invoice

Invoice:

- Store information
- Order ID
- Date
- Staff
- Items
- Quantity
- Price
- Discount
- Tax
- Total
- Payment method
- QR code

---

# 23. Table Management

Hiển thị sơ đồ bàn.

Trạng thái:

- Available
- Occupied
- Reserved
- Cleaning

Khi chọn bàn:

- View current order
- Create order
- Merge order
- Split bill
- Transfer table

---

# 24. Admin Dashboard

Dashboard hiển thị:

- Today's revenue
- Orders today
- Average order value
- Customers
- Best selling product
- Cancelled orders
- Pending orders

Charts:

- Revenue by day
- Revenue by month
- Orders by hour
- Sales by category
- Top products
- Payment method distribution

---

# 25. Category Management

Admin CRUD Category.

Fields:

- Category name
- Description
- Image
- Display order
- Active status

Actions:

- Create
- View
- Edit
- Delete
- Enable / Disable
- Reorder

---

# 26. Product Management

Admin CRUD Product.

Fields:

- Name
- SKU
- Description
- Category
- Image
- Price
- Cost
- Size
- Topping
- Ingredients
- Calories
- Status
- Available quantity

Actions:

- Create
- Edit
- Delete
- Duplicate
- Enable / Disable
- Mark as sold out

Không xóa vật lý sản phẩm đã phát sinh order. Sử dụng inactive/soft delete.

---

# 27. Topping / Option Management

Quản lý:

- Size
- Topping
- Sugar level
- Ice level
- Temperature
- Extra options

Ví dụ:

```text
Topping
----------------
Pearl        +5,000
Cheese foam +10,000
Jelly        +5,000
```

---

# 28. Promotion / Coupon

Admin tạo:

- Discount percentage
- Fixed discount
- Buy X Get Y
- Free topping
- Free drink
- Combo

Điều kiện:

- Minimum order
- Specific product
- Specific category
- Customer level
- Date range
- Usage limit

---

# 29. Inventory

Theo dõi:

- Nguyên liệu
- Tồn kho
- Nhập kho
- Xuất kho
- Điều chỉnh tồn kho

Ví dụ:

```text
Coffee beans

Stock: 15 kg
Low stock threshold: 5 kg

Status: In stock
```

Khi tồn kho thấp:

- Low stock alert

---

# 30. Recipe Management

Mỗi sản phẩm có công thức.

Ví dụ:

```text
Latte

Coffee beans     18g
Milk             180ml
Ice              150g
```

Khi bán sản phẩm:

- Tự động trừ nguyên liệu
- Tính cost
- Hỗ trợ tính gross profit

---

# 31. Customer Management

Admin xem:

- Customer
- Phone
- Total orders
- Total spending
- Loyalty points
- Membership
- Last order

Actions:

- Search
- Filter
- View detail
- Order history
- Adjust loyalty points

---

# 32. Employee Management

Quản lý:

- Employee
- Role
- Status
- Shift
- Permission

Roles:

- Admin
- Manager
- Staff
- Barista

Permission ví dụ:

```text
ORDER_CREATE
ORDER_UPDATE
ORDER_CANCEL
ORDER_PAYMENT
PRODUCT_CREATE
PRODUCT_UPDATE
REPORT_VIEW
USER_MANAGE
```

---

# 33. Shift Management

Nhân viên:

- Start shift
- End shift

Thông tin:

- Opening cash
- Closing cash
- Cash sales
- Difference

Admin xem:

- Shift history
- Sales by staff
- Cash discrepancy

---

# 34. Reports & Analytics

Các báo cáo:

## Sales Report

- Revenue
- Orders
- Average order value

## Product Report

- Best selling products
- Worst selling products

## Category Report

- Revenue by category

## Customer Report

- New customers
- Returning customers

## Payment Report

- Cash
- QR
- Card
- E-wallet

## Profit Report

- Revenue
- Cost
- Gross profit

Hỗ trợ:

- Date filter
- Export Excel
- Export PDF

---

# 35. Audit Log

Ghi nhận:

```text
User
Action
Module
Timestamp
Old value
New value
IP
```

Ví dụ:

```text
Nguyen Van A

Updated product
Latte

Price:
45,000 → 50,000

27/08/2026 14:32
```

---

# 36. Settings

## Store

- Store name
- Address
- Phone
- Logo
- Opening hours

## Ordering

- Minimum order
- Preparation time
- Enable dine-in
- Enable takeaway

## Payment

- Payment methods

## Loyalty

- Point earning rules
- Membership rules

## Notification

- Email
- SMS
- Push notification

---

# 37. Authentication

## Customer

- Login
- Register
- Logout
- Forgot password
- OTP
- Google Login
- Phone Login

## Staff / Admin

- Login
- Logout
- Forgot password
- Change password

Phân quyền dựa trên:

- Role
- Permission

---

# 38. Routes

## Customer

```text
/
/menu
/menu/:id
/cart
/checkout
/orders
/orders/:id
/queue
/loyalty
/favorites
/profile
/notifications
```

## Staff

```text
/pos
/pos/orders
/pos/orders/:id
/pos/kitchen
/pos/tables
/pos/invoices
```

## Admin

```text
/admin
/admin/dashboard
/admin/products
/admin/categories
/admin/options
/admin/orders
/admin/customers
/admin/employees
/admin/inventory
/admin/recipes
/admin/promotions
/admin/reports
/admin/shifts
/admin/audit-logs
/admin/settings
```

---

# 39. Design System

Phong cách:

- Modern Coffee Shop
- Minimal
- Clean
- Premium
- Friendly
- Responsive
- Mobile-first cho Customer
- Desktop-first cho POS/Admin

## Màu sắc

Tone chính:

- Coffee Brown
- Dark Brown
- Cream / Beige
- White
- Caramel / Orange accent

## Typography

Ưu tiên:

- Inter
- Plus Jakarta Sans
- Manrope

## Components

- Button
- Input
- Select
- Checkbox
- Radio
- Switch
- Badge
- Card
- Modal
- Drawer
- Toast
- Dropdown
- Tabs
- Table
- Pagination
- Breadcrumb
- Avatar
- Tooltip
- Skeleton

Mỗi component có:

- Default
- Hover
- Active
- Disabled
- Loading
- Error

---

# 40. Responsive Design

Customer phải hoạt động tốt trên:

- Mobile
- Tablet
- Desktop

Mobile navigation:

```text
Home
Menu
Orders
Loyalty
Profile
```

POS/Admin tối ưu cho:

- 1366x768
- 1440x900
- 1920x1080

---

# 41. Real-time

Frontend cần sẵn sàng cho realtime.

Các chức năng:

- New order
- Order status
- Queue number
- Kitchen order
- Payment status
- Notification

Có thể sử dụng:

- WebSocket
- STOMP
- Server-Sent Events

Không hard-code dữ liệu realtime.

---

# 42. Loading / Empty / Error

Mọi màn hình phải có đầy đủ state.

## Loading

Sử dụng skeleton loading.

## Empty

Ví dụ:

```text
Your cart is empty

Start exploring our menu.
```

## Error

```text
Something went wrong.

Please try again.
```

## Success

Sử dụng toast hoặc inline success state.

---

# 43. Accessibility

Đảm bảo:

- Keyboard navigation
- Proper contrast
- Focus state
- Accessible button
- Accessible form
- Screen reader friendly
- Không chỉ dùng màu để biểu thị trạng thái

---

# 44. Business Rules

1. Không cho phép đặt sản phẩm Sold Out.
2. Không cho checkout nếu cart rỗng.
3. Giá cập nhật realtime khi thay đổi size/topping.
4. Không cho thanh toán order đã cancelled.
5. Loyalty point chỉ cộng khi order hoàn thành và thanh toán thành công.
6. Dine-in phải có Table Number.
7. Takeaway không yêu cầu Table Number.
8. Staff chỉ truy cập module được cấp permission.
9. Không xóa vật lý sản phẩm đã có lịch sử order.
10. Coupon hết hạn không được sử dụng.
11. Coupon vượt usage limit không được sử dụng.
12. Sản phẩm hết nguyên liệu có thể tự động chuyển Sold Out.
13. Admin có thể override trạng thái tồn kho nếu có quyền.

---

# 45. Order Status

Chuẩn hóa:

```text
PENDING
CONFIRMED
PREPARING
READY
COMPLETED
CANCELLED
```

Payment status:

```text
UNPAID
PENDING
PAID
FAILED
REFUNDED
```

---

# 46. Mock Data

Nếu backend chưa có, tạo mock data.

Cần tối thiểu:

- 20+ products
- 8 categories
- 10 customers
- 20 orders
- 10 employees
- 10 promotions
- Inventory
- Recipes
- Sales statistics

Mock data phải đủ để test:

- Search
- Filter
- Pagination
- Sorting
- Dashboard
- Order status
- Queue
- Loyalty
- Inventory

---

# 47. Service Layer

Tạo service abstraction:

```text
authService
productService
categoryService
orderService
paymentService
customerService
loyaltyService
promotionService
inventoryService
recipeService
employeeService
shiftService
reportService
```

API layer phải được thiết kế sao cho sau này có thể thay mock API bằng Spring Boot API mà không phải thay đổi UI.

---

# 48. State Management

## Zustand

Dùng cho client state như:

- Cart
- User session
- UI state
- Selected table
- POS state

## TanStack Query

Dùng cho server state:

- Products
- Categories
- Orders
- Customers
- Inventory
- Reports
- Promotions

Không lưu server data dư thừa trong Zustand nếu không cần thiết.

---

# 49. UX Flow

## Customer

```text
Home
 ↓
Menu
 ↓
Product Detail
 ↓
Add to Cart
 ↓
Cart
 ↓
Checkout
 ↓
Payment
 ↓
Order Tracking
 ↓
Order Completed
 ↓
Earn Points
```

## Staff

```text
Login
 ↓
POS
 ↓
Create Order
 ↓
Payment
 ↓
Kitchen
 ↓
Preparing
 ↓
Ready
 ↓
Completed
```

## Admin

```text
Login
 ↓
Dashboard
 ↓
Products / Orders / Customers
 ↓
Reports
```

---

# 50. Phases

## Phase 1 - Customer

- Home
- Menu
- Product detail
- Cart
- Checkout
- Payment
- Order tracking
- Queue

## Phase 2 - Staff

- POS
- Order management
- Kitchen display
- Invoice
- Table management

## Phase 3 - Admin

- Dashboard
- Product management
- Category management
- Order management
- Customer management

## Phase 4 - Advanced

- Loyalty
- Promotion
- Inventory
- Recipe
- Employee
- Shift
- Reports
- Audit log
- Settings

---

# 51. Yêu cầu UI/UX quan trọng

Không tạo giao diện CRUD đơn điệu.

Hệ thống phải có cảm giác như một sản phẩm SaaS/POS thương mại thực tế.

Ưu tiên:

- Visual hierarchy rõ ràng
- Ít thao tác
- CTA rõ ràng
- Feedback tức thời
- Responsive
- Loading state
- Empty state
- Error state
- Confirmation cho destructive action
- Search/filter dễ sử dụng
- Dashboard trực quan

## Customer

Tối ưu flow:

```text
Mở website
→ Chọn món
→ Tùy chỉnh
→ Thêm giỏ hàng
→ Checkout
→ Thanh toán
→ Theo dõi order
```

## Staff

Tối ưu:

```text
Chọn món
→ Xác nhận order
→ Thanh toán
→ Chuyển bar
→ Hoàn thành
```

## Admin

Tối ưu:

```text
Theo dõi hoạt động
→ Quản lý
→ Phân tích
→ Ra quyết định
```

---

# 52. Tiêu chuẩn triển khai

Khi xây dựng frontend:

1. Phân tích requirements.
2. Xây dựng sitemap.
3. Xây dựng user flow.
4. Xây dựng design system.
5. Xây dựng reusable components.
6. Xây dựng layout Customer.
7. Xây dựng Customer Ordering Flow.
8. Xây dựng Staff POS.
9. Xây dựng Kitchen Display.
10. Xây dựng Admin Dashboard.
11. Tạo mock data.
12. Tạo mock API/service.
13. Implement state management.
14. Implement responsive.
15. Implement loading/empty/error states.
16. Kiểm tra navigation.
17. Kiểm tra các flow chính.
18. Chuẩn bị API abstraction để kết nối Spring Boot.

Không chỉ tạo screenshot hoặc static mockup.

Tất cả màn hình cần có khả năng tương tác thực tế:

- Navigation
- Search
- Filter
- Cart
- Forms
- Modal
- Checkout
- Order flow
- Status transition
- Dashboard
- Tables
- Pagination
- Notifications

---

# 53. Mục tiêu cuối cùng

Xây dựng một hệ thống:

> **Coffee Shop Ordering & Management System**

bao gồm:

```text
┌───────────────────────────────────────────────┐
│                  CUSTOMER                     │
│                                               │
│ Home → Menu → Cart → Checkout → Payment      │
│                         ↓                     │
│                  Order Tracking               │
└───────────────────────┬───────────────────────┘
                        │
                        ▼
┌───────────────────────────────────────────────┐
│                  STAFF POS                    │
│                                               │
│ Order → Payment → Kitchen → Ready → Complete │
└───────────────────────┬───────────────────────┘
                        │
                        ▼
┌───────────────────────────────────────────────┐
│             ADMIN / OWNER                     │
│                                               │
│ Dashboard · Products · Orders · Customers    │
│ Inventory · Promotion · Employees · Reports  │
└───────────────────────────────────────────────┘
```

Mục tiêu là tạo ra một frontend có kiến trúc rõ ràng, UX tốt, responsive, có thể mở rộng và sẵn sàng tích hợp với backend Spring Boot trong tương lai.
