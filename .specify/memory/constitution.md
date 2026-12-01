# Artisan Cafe Constitution

## Core Principles

### I. Tách nghiệp vụ khỏi giao diện

- Component PHẢI chỉ hiển thị dữ liệu và phát sự kiện. Phép tính giá, giảm giá, tồn kho, công và
  lương PHẢI nằm ngoài component, trong module gọi được độc lập.
- Mọi truy cập dữ liệu PHẢI đi qua tầng service. Component KHÔNG ĐƯỢC gọi API hoặc đọc mock data
  trực tiếp.
- Mock service và service thật PHẢI dùng chung một interface TypeScript.
- Dữ liệu máy chủ PHẢI nằm trong server state; giỏ hàng, phiên, bàn đang chọn và trạng thái POS nằm
  trong client state. KHÔNG ĐƯỢC sao chép dữ liệu máy chủ sang client store khi không cần.

Lý do: FE chạy bằng mock trước và sẽ nối Spring Boot sau mà không phải sửa giao diện.

### II. Đúng tiền, đúng kho, truy vết được

- Số tiền PHẢI là số nguyên VND. KHÔNG ĐƯỢC tính tiền bằng số thực có phần lẻ.
- Giao diện PHẢI dùng tiếng Việt và định dạng `vi-VN`. Mỗi loại định dạng tiền, ngày, giờ PHẢI có
  đúng một hàm dùng chung.
- Đơn vị nguyên liệu PHẢI ghi rõ, quy đổi đơn vị nhập sang đơn vị kho PHẢI dùng hệ số đã khai báo.
- Món đã phát sinh đơn KHÔNG ĐƯỢC xóa vật lý. Đơn đã thanh toán, phiếu kho, ca két đã chốt và bảng
  lương đã chốt KHÔNG ĐƯỢC sửa hoặc xóa trực tiếp; PHẢI dùng bút toán điều chỉnh.
- Hủy đơn, hoàn tiền, đổi giá, sửa công, lệch két và điều chỉnh kho PHẢI ghi nhật ký gồm người làm,
  thời điểm, giá trị trước và sau.

Lý do: sai lệch tiền, hàng và công là rủi ro lớn nhất của quán, nên mọi con số phải giải thích được.

### III. Quy tắc nghiệp vụ là bất biến

- Đơn PHẢI theo các trạng thái `PENDING`, `CONFIRMED`, `PREPARING`, `READY`, `COMPLETED`,
  `CANCELLED`; thanh toán theo `UNPAID`, `PENDING`, `PAID`, `FAILED`, `REFUNDED`.
- Chuyển trạng thái không hợp lệ PHẢI bị từ chối. Đơn `CANCELLED` KHÔNG ĐƯỢC thanh toán.
- Đơn tại chỗ PHẢI có số bàn; đơn mang đi không yêu cầu số bàn.
- Món hết KHÔNG ĐƯỢC đặt, giỏ rỗng KHÔNG ĐƯỢC thanh toán, mã hết hạn hoặc hết lượt KHÔNG ĐƯỢC dùng.
- Điểm chỉ được cộng khi đơn `COMPLETED` và thanh toán `PAID`.
- Mỗi spec chạm vào các quy tắc này PHẢI nêu tình huống chấp nhận cho cả đường đúng và đường bị
  từ chối.

Lý do: web khách, POS và màn pha chế dùng chung một đơn nên không được hiểu quy tắc khác nhau.

### IV. Kiểm thử nơi sai sẽ mất tiền

- Logic giá, khuyến mãi, điểm, trạng thái đơn, trừ kho theo công thức, đối chiếu két, tính công và
  tính lương PHẢI có kiểm thử tự động, kèm ca biên và ca bị từ chối.
- Sửa lỗi trong các vùng trên PHẢI thêm kiểm thử tái hiện lỗi.
- `npm run lint` và `npm run build` PHẢI đạt trước khi gộp thay đổi FE.
- Màn chỉ trình bày không bắt buộc kiểm thử tự động, nhưng PHẢI kiểm tra thủ công theo tình huống
  chấp nhận trong spec.
- Với các vùng bắt buộc ở trên, nguyên tắc này thay thế mặc định "Tests are OPTIONAL" của mẫu tasks.

Lý do: dồn công kiểm thử vào nơi lỗi gây thiệt hại trực tiếp.

### V. Quyền tối thiểu và bảo vệ dữ liệu

- Mỗi màn và thao tác của nhân viên PHẢI khai báo quyền cần có trong spec.
- Ẩn nút trên giao diện KHÔNG ĐƯỢC coi là kiểm soát truy cập; máy chủ PHẢI xác nhận quyền.
- Hoàn tiền và hủy món đã gửi pha chế PHẢI cần quyền quản lý hoặc PIN quản lý.
- Lương chỉ hiển thị cho người có quyền và chính nhân viên đó.
- Mật khẩu, PIN, khóa API và dữ liệu khách thật KHÔNG ĐƯỢC nằm trong mã nguồn, mock data hoặc log.

Lý do: hệ thống giữ tiền, lương và số điện thoại khách, nhiều người dùng chung một thiết bị quầy.

### VI. Trải nghiệm đủ trạng thái và tiếp cận được

- Web khách PHẢI làm cho điện thoại trước; POS và quản trị PHẢI dùng được ở 1366x768, 1440x900 và
  1920x1080.
- Mỗi màn có dữ liệu PHẢI có trạng thái đang tải, trống, lỗi và thành công.
- Thao tác khó hoàn tác PHẢI có bước xác nhận. KHÔNG ĐƯỢC dùng `alert()` cho phản hồi người dùng.
- Chữ PHẢI đạt tương phản 4,5:1 (chữ lớn 3:1), thao tác được bằng bàn phím, có tiêu điểm nhìn thấy
  và không chỉ dùng màu để báo trạng thái. Vùng chạm trên web khách và POS PHẢI từ 44px.
- Màu, chữ và khoảng cách PHẢI lấy từ token chung. KHÔNG ĐƯỢC thêm mã màu rời trong component mới.

Lý do: nhân viên thao tác vội ở quầy và khách dùng nhiều loại thiết bị.

## Ràng buộc kỹ thuật

- FE nằm trong `cafe-fe/`, dùng React, TypeScript, Vite, Tailwind CSS và Lucide React.
- Khi tính năng cần, PHẢI dùng React Router, TanStack Query, Zustand, React Hook Form, Zod và Axios
  theo tài liệu dự án. Thêm thư viện cùng vai trò PHẢI nêu lý do trong plan.
- Mã mới PHẢI tổ chức theo `features/`, `layouts/` và `pages/` cho customer, staff, admin. Chỉ chuyển
  mã cũ khi tính năng đang làm chạm tới nó.
- Dữ liệu realtime (đơn mới, trạng thái món, hàng chờ, thanh toán) PHẢI đi qua một lớp trừu tượng để
  thay được WebSocket, STOMP hoặc SSE.
- Thuế suất, quy tắc hóa đơn điện tử, mức lương và tỷ lệ bảo hiểm PHẢI là cấu hình. KHÔNG ĐƯỢC ghi
  cứng trong mã. Đi trễ chỉ trừ phần thời gian không làm, không phạt tiền.
- TODO(TEST_FRAMEWORK): chưa chọn công cụ kiểm thử; PHẢI chọn trong plan của tính năng đầu tiên thuộc
  phạm vi nguyên tắc IV.
- TODO(TAX_RULES): PHẢI xác nhận với kế toán trước khi viết spec hóa đơn điện tử.

## Quy trình phát triển

1. Nguồn yêu cầu là `cafe-fe/cafe-ordering-management-project.md` và
   [canvas màn hình](https://claude.ai/artifact/LpgcoggvgLXwNQmg3Vetx8). Nếu hai nguồn khác nhau,
   spec PHẢI nêu rõ lựa chọn. Số liệu trên canvas chỉ là mẫu.
2. Mỗi tính năng PHẢI đi qua specify, plan, tasks, implement và converge. Mỗi user story PHẢI chạy
   và kiểm tra được độc lập.
3. Chỗ chưa rõ ảnh hưởng tới tiền, kho, lương hoặc quyền PHẢI được làm rõ trước khi lập plan.
4. Mỗi plan PHẢI điền Constitution Check cho cả sáu nguyên tắc. Vi phạm PHẢI ghi trong Complexity
   Tracking kèm lý do và phương án đơn giản hơn đã loại.
5. Mỗi tính năng PHẢI làm trên nhánh riêng và được xem lại trước khi gộp vào `main`.
6. Thứ tự ưu tiên mặc định theo tài liệu dự án: khách hàng, bán hàng tại quầy, quản trị, rồi phần
   nâng cao. Chủ dự án có thể đổi thứ tự.

## Governance

- Constitution này đứng trên các quy ước khác của dự án. Khi mâu thuẫn, constitution có hiệu lực.
- Sửa đổi PHẢI nêu lý do, tác động tới spec đang mở và được chủ dự án chấp thuận.
- Phiên bản theo semantic versioning: MAJOR khi bỏ hoặc định nghĩa lại nguyên tắc, MINOR khi thêm
  hoặc mở rộng đáng kể, PATCH khi làm rõ câu chữ.
- Mỗi lần xem lại thay đổi PHẢI kiểm tra tuân thủ. Mã có trước bản này được giữ nguyên cho tới khi
  bị chạm tới; phần được sửa PHẢI tuân thủ.

**Version**: 1.0.0 | **Ratified**: 2026-12-01 | **Last Amended**: 2026-12-01
