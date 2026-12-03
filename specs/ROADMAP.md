# Lộ trình và hiểu biết nghiệp vụ

## 1. Luồng nghiệp vụ

> Quyết định mới của chủ dự án: quán không xếp bàn. Đơn tại quán và mang đi đều
> nhận số gọi để khách nhận món tại quầy. Bỏ các chức năng bàn khỏi giao diện;
> dữ liệu và API bàn cũ được giữ để tương thích lịch sử. Quyết định này thay thế
> các mô tả chọn bàn/QR bàn trong tài liệu lịch sử bên dưới.
>
> Quyết định mới của chủ dự án: bỏ bước duyệt bằng PIN. Các thao tác nhạy cảm chỉ
> được thực hiện bởi nhân viên đang đăng nhập có quyền trực tiếp tương ứng và vẫn
> phải ghi nhật ký; quyết định này thay thế D12 và các yêu cầu PIN lịch sử bên dưới.

**Tại chỗ.** Nhân viên hoặc khách quét QR tạo đơn gắn bàn → xác nhận → pha chế → sẵn sàng → phục vụ → thu tiền →
hoàn thành, bàn chuyển chờ dọn. Được trả sau.

**Mang đi.** Tạo đơn, cấp số gọi → trả trước → xác nhận → pha chế → sẵn sàng, gọi số → khách nhận → hoàn thành.

**Tiền.** Thu tiền mặt phải thuộc ca két đang mở. VNPAY chỉ tin IPN hoặc API tra cứu. Hoàn tiền cần người có quyền
duyệt. Chốt ca đối chiếu tiền đếm với tiền phải có.

**Kho.** Nhập, trả, kiểm, hủy, điều chỉnh bằng phiếu. Bắt đầu pha thì trừ nguyên liệu theo công thức, size, tùy chọn
và kênh bán. Giá vốn bình quân.

**Nhân sự.** Xếp ca → công bố → chấm công → duyệt công → kỳ lương → chốt → trả. Tạm ứng là phiếu chi.

**Khách.** Cộng điểm một lần khi đơn vừa hoàn thành vừa đã trả. Hạng theo tổng chi. Đổi điểm lấy quà hoặc giảm tiền.

## 2. Quyết định nghiệp vụ

| Mã | Quyết định |
|---|---|
| D01 | Đơn chỉ được `COMPLETED` khi `payment_status = PAID`, cả hai kênh. Service kiểm tra, database không bắt buộc |
| D02 | Mang đi phải trả trước khi `CONFIRMED` nếu `order.takeaway_prepaid = true`. Tại chỗ được xác nhận khi chưa trả |
| D02a | Khi đơn `PENDING` được thanh toán đủ (`PAID`), tự chuyển sang `CONFIRMED`; thanh toán một phần không tự xác nhận. Không chuyển lại đơn đã xác nhận, đang pha chế, sẵn sàng hoặc đã kết thúc |
| D03 | Gọi thêm: đơn `PENDING`, `CONFIRMED`, `PREPARING` chưa trả thì thêm vào đơn; `READY` hoặc đã trả thì tạo đơn mới cùng bàn, `parent_order_id` là đơn cũ. Đơn mang đi `READY` hoặc đã trả thì không gọi thêm (409 `ORDER_LOCKED`), nhân viên tạo đơn mới tại quầy (chủ dự án duyệt 2026-12-01) |
| D04 | Pha chế thao tác ở mức đơn, vì database chuyển mọi món `QUEUED` khi đơn vào `PREPARING`. Món thêm sau lúc đó được bắt đầu riêng. Lọc quầy BAR, BAKERY chỉ để xem |
| D05 | Đơn web và QR bị từ chối khi món không đủ nguyên liệu (`v_variant_availability`) và `auto_sold_out`. POS chỉ cảnh báo, vẫn bán, tồn được âm |
| D06 | Ưu đãi hạng (`TIER`) tự thêm khi gắn khách. Áp mã không dùng chung thì service gỡ `TIER` trước; gỡ mã thì thêm lại `TIER` |
| D07 | Khuyến mãi không mã (giờ vàng) do service chọn chương trình giảm nhiều nhất đang hợp lệ, áp khi xác nhận hoặc khi mở màn thanh toán nếu đơn chưa có ưu đãi `PROMOTION`. Hợp lệ lúc áp thì giữ tới khi thanh toán |
| D08 | Đổi điểm trên đơn chỉ làm ngay trước thanh toán, mỗi đơn một lần, không gỡ được trừ khi hủy đơn |
| D09 | Hoàn một phần không thu lại điểm. Hoàn toàn bộ thì database thu lại tối đa số điểm còn |
| D10 | Chia đều hóa đơn là nhiều lần thanh toán trên một đơn. Tách theo món là tạo đơn con. Gộp chỉ khi cả hai đơn chưa thu |
| D11 | Xem và chốt lương, xem lãi lỗ: chỉ chủ quán trong giai đoạn này. Canvas ghi quản lý cần PIN, để sau |
| D12 | Duyệt bằng PIN: quản lý nhập mã nhân viên và PIN tại máy, nhận mã duyệt dùng một lần trong 2 phút cho đúng một thao tác. Nhân viên không được tự duyệt thao tác của mình bằng PIN người khác qua API khác |
| D13 | OTP in ra log ở profile `dev`, không gửi SMS. Profile khác thì tắt đăng nhập OTP |
| D14 | Hóa đơn điện tử chỉ mô phỏng. Không tích hợp thuế |
| D15 | Thuế suất và tỷ lệ bảo hiểm do chủ quán nhập trong cài đặt; chưa nhập thì chức năng phụ thuộc báo `SETTING_MISSING` |
| D16 | Ảnh món lưu ở volume, tối đa 2 MB, JPEG, PNG, WebP; đặt tên bằng UUID |
| D17 | Giờ kinh doanh theo `Asia/Ho_Chi_Minh`; API dùng ISO-8601 có múi giờ |
| D18 | Giờ nghỉ trong ca không trừ. Trễ trong `attendance.grace_minutes` thì không tính thiếu, vượt thì tính toàn bộ số phút trễ |

Chủ dự án đã duyệt D01 đến D18 ngày 2026-12-01. Muốn đổi phải hỏi chủ dự án.

## 3. Chỗ hở của nền hiện tại, phải vá trong 003

| Mã | Vấn đề | Cách vá |
|---|---|---|
| G01 | JWT chưa phân biệt loại; token khách có `sub` trùng mã nhân viên sẽ thành nhân viên | Thêm claim `typ` là `STAFF` hoặc `CUSTOMER`, bộ chuyển đổi từ chối token thiếu hoặc sai `typ` |
| G02 | Nhật ký không biết khách thao tác | V11: `audit_log.customer_id`, `current_customer_id()`, `order_status_history.changed_by_customer` |
| G03 | Thu ngân có PIN quản lý vẫn không hủy được món đã pha, vì trigger xét người đang đăng nhập | V11: `order_items.cancel_reason`, `cancel_approved_by`; trigger xét người duyệt |
| G04 | Khách vãng lai không có cách theo dõi đơn của mình | V11: `orders.guest_token uuid` |
| G05 | Không giới hạn đoán mật khẩu và PIN | V11: cột đếm sai và thời điểm khóa ở `employees`; 5 lần sai khóa 5 phút; không ghi các cột đếm vào nhật ký |
| G06 | Bấm hai lần tạo hai đơn hoặc thu hai lần | V11: bảng `request_keys`; API ghi tiền và tạo đơn nhận `Idempotency-Key` |
| G07 | Thiếu cài đặt trả trước và hạn VNPAY | V11: `order.takeaway_prepaid`, `payment.vnpay_expire_minutes` |

## 4. Quy ước API

- Tiền là số nguyên VND. Danh sách trả `PageResponse`. Lỗi trả `ApiError { code, message, fields }`.
- 400 dữ liệu sai, 401 chưa đăng nhập, 403 thiếu quyền, 404 không có, 409 trái quy tắc, 423 đang bị khóa.
- Đường dẫn: `/api/menu`, `/api/public` không cần đăng nhập; `/api/customer` cho khách; `/api/pos` cho nhân viên;
  `/api/admin` cho quản trị; `/api/me` cho nhân viên xem của mình.
- `Idempotency-Key` (UUID) bắt buộc ở: tạo đơn, thanh toán, hoàn tiền, ghi phiếu kho, phiếu thu chi, chốt ca, chốt lương.
  Trùng khóa và cùng nội dung thì trả kết quả cũ; khác nội dung thì 409 `IDEMPOTENCY_MISMATCH`.
- Thao tác cần duyệt nhận thêm `approvalToken` (D12).
- Realtime phát **sau khi commit**, chỉ gửi mã và trạng thái, máy khách gọi lại API để lấy chi tiết.
  Kênh: `/topic/public/queue`, `/topic/staff/orders`, `/topic/staff/kitchen`, `/topic/staff/tables`,
  `/topic/staff/payments`, `/user/queue/orders` cho khách đã đăng nhập.
- **Quyết định D19: package theo tầng, chủ dự án duyệt 2026-12-01.** Dưới `com.artisan.cafe`:
  `CafeBeApplication.java`; `common/enums/` chứa enum nghiệp vụ và `ErrorCode`;
  `configuration/` chứa cấu hình Spring, JWT, WebSocket, OpenAPI, `AppProperties`,
  `SessionContextTransactionManager`, Jackson và bộ lọc; `controller/` chứa controller mỏng chỉ gọi service;
  `dto/request/`, `dto/response/` chứa DTO class (không record), `PageResponse`, `ApiError` ở response;
  `exception/` chứa `AppException`, `GlobalExceptionHandler`; `mapper/` chứa MapStruct mapper;
  `model/` chứa JPA entity; `repository/` chứa Spring Data repository và truy vấn báo cáo bằng `JdbcClient` đọc view;
  `service/` chứa interface `*Service`; `service/impl/` chứa `*ServiceImpl` (`@Service`, `@Transactional`),
  job, publisher realtime và xử lý idempotency, approval; `utils/` chứa hàm thuần không phụ thuộc Spring
  (tính tiền, chữ ký VNPAY, thời gian). Giữ `dev/` cho công cụ profile dev.
  Không chia thư mục controller theo POS/admin: dùng `@RequestMapping` cho tiền tố URL.
  Kiểm thử giữ package gốc `com.artisan.cafe` và `support/`.
- Cột do database sinh hoặc trigger đổi: ánh xạ `insertable = false, updatable = false`; sau khi ghi phải `refresh`.

## 5. Quyền theo thao tác

| Quyền | Thao tác |
|---|---|
| `ORDER_CREATE` | tạo, sửa, xác nhận, giao, hoàn thành đơn; bàn; đặt bàn |
| `KITCHEN_UPDATE` | bắt đầu pha, báo xong |
| `ORDER_PAYMENT` | thu tiền, tạo giao dịch VNPAY tại quầy |
| `ORDER_CANCEL`, `ORDER_REFUND`, `ORDER_DISCOUNT` | duyệt hủy món đã pha, hoàn tiền, giảm giá tay |
| `CASH_SHIFT`, `CASH_APPROVE` | mở, chốt ca; duyệt lệch |
| `PRODUCT_MANAGE` | thực đơn, công thức, khuyến mãi, quà, khách hàng, cài đặt bán hàng |
| `STOCK_MANAGE`, `STOCK_APPROVE` | lập phiếu; duyệt phiếu |
| `SHIFT_MANAGE` | xếp ca, đổi ca, nghỉ phép, chấm công |
| `PAYROLL_VIEW`, `PAYROLL_FINALIZE` | xem lương; tạo, sửa, chốt kỳ lương |
| `REPORT_VIEW` | doanh thu chi tiết, lãi lỗ, thu chi, nhật ký, hóa đơn điện tử |
| `USER_MANAGE` | nhân viên, vai trò, cài đặt hệ thống |

Vai trò có quyền dạng cần PIN (thu ngân, pha chế) phải kèm `approvalToken`. Quản lý không có `REPORT_VIEW` trực
tiếp nên chỉ xem tổng quan trong ngày và ca két; báo cáo chi tiết là của chủ quán (D11).

## 6. Thứ tự làm

| Đợt | Tính năng | Phụ thuộc | Làm song song được với |
|---|---|---|---|
| 1 | 003-orders | 002 | 011 |
| 1 | 011-fe-foundation | 002 | 003 |
| 2 | 004-payments | 003 | 006, 007, 008 |
| 2 | 006-menu-admin | 003 | 004, 007, 008 |
| 2 | 007-inventory | 003 | 004, 006, 008 |
| 2 | 008-hr | 003 | 004, 006, 007 |
| 3 | 005-customers-loyalty | 004, 006, 008 (số migration) | 009, 010 |
| 3 | 009-payroll | 007, 008 | 005, 010 |
| 3 | 010-finance-reports | 004, 007 | 005, 009 |
| 4 | 012-fe-customer | 005, 011 | 013, 014 |
| 4 | 013-fe-pos | 004, 011 | 012, 014 |
| 4 | 014-fe-admin | 006 đến 010, 011 | 012, 013 |

Số migration giữ chỗ để không đụng nhau: V11 cho 003, V12 cho 008, V13 cho 005, V14 cho 009, V15 dự phòng cho
010. Tính năng khác không cần migration; nếu cần thì lấy từ V16 trở đi và ghi vào đây. Flyway từ chối số nhỏ hơn số đã chạy. Trong một đợt, gộp theo số migration tăng dần.

## 7. Màn canvas và tính năng

| Tính năng BE / FE | Màn trong `docs/canvas` |
|---|---|
| 003 / 013 | Main, Tables, Orders, Kds, SplitBill, QueueBoard, OpenShift (đăng nhập) |
| 004 / 013 | Pay, Invoice, CloseShift, OpenShift (mở ca) |
| 003, 004, 005 / 012 | CustHome, CustLogin, Checkout, CustPay, Tracking, History, Loyalty, Profile, Favorites, Notices |
| 006 / 014 | Products, ProductForm, Options, Recipes, Promotions |
| 005 / 014 | Customers |
| 007 / 014 | Stock, Receipt, Stocktake, Waste, Suppliers |
| 008 / 014 | Staff, Schedule, Attendance, Roles, MyShift |
| 009 / 014 | Payroll, Payslip |
| 010 / 014 | Dashboard, AdminOrders, Revenue, Profit, MenuReport, Cashbook, ShiftReport, EInvoice, AuditLog, Settings |
| 011 | PosBar, AdminNav, CustNav, States |

## 8. Bảng và tính năng sở hữu

| Tính năng | Bảng |
|---|---|
| 002 | employees, roles, permissions, role_permissions, employee_roles (đăng nhập) |
| 003 | areas, cafe_tables, table_reservations, daily_counters, orders, order_items, order_item_options, order_status_history, order_table_moves, request_keys |
| 004 | payments, payment_refunds, payment_gateway_events, cash_shifts |
| 005 | customers, otp_codes, customer_favorites, notifications, membership_tiers, points_ledger, rewards, reward_redemptions, order_discounts, product_reviews |
| 006 | categories, products, product_variants, option_groups, option_values, product_option_groups, recipe_items, option_recipe_items, option_scales, promotions, promotion_products, promotion_categories |
| 007 | ingredients, purchase_units, suppliers, stock_documents, stock_document_lines, stock_movements |
| 008 | shift_templates, shift_assignments, shift_swap_requests, leave_requests, attendances, compensations |
| 009 | payroll_periods, payslips |
| 010 | expense_categories, cash_transactions, einvoices, settings, audit_log |

Giảm giá tay trên đơn làm ở 004; ưu đãi hạng, mã và quà làm ở 005, cùng bảng `order_discounts`.

## 9. Còn phải hỏi người

- Thuế suất và quy định hóa đơn điện tử (TAX_RULES). Không chặn việc code vì D14, D15.
- `TmnCode` và `HashSecret` VNPAY: nhóm tự đăng ký tại https://pay.vnpaytest.vn/dev-registration, điền vào `database/.env`.
- Nội dung thật: địa chỉ, số điện thoại quán, ảnh món.
