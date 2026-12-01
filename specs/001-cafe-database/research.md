# Research

- **Decision**: PostgreSQL 16. **Rationale**: chủ dự án chọn; có chỉ mục điều kiện và chống trùng khoảng
  thời gian. **Alternatives considered**: MySQL 8.
- **Decision**: migration SQL đặt tên kiểu Flyway. **Rationale**: Spring Boot chạy trực tiếp được.
  **Alternatives considered**: Liquibase, để Hibernate tự sinh lược đồ.
- **Decision**: trạng thái dùng `text` kèm CHECK. **Rationale**: thêm giá trị dễ, hợp với enum dạng chuỗi
  của Java. **Alternatives considered**: kiểu `enum` của PostgreSQL.
- **Decision**: trừ kho khi món chuyển `PREPARING`. **Rationale**: đúng lúc dùng nguyên liệu.
  **Alternatives considered**: trừ khi thanh toán, sai với đơn trả sau.
- **Decision**: giá vốn bình quân gia quyền. **Rationale**: đơn giản, khớp canvas.
  **Alternatives considered**: FIFO theo lô; lô hiện chỉ dùng theo dõi hạn.
- **Decision**: kiểm thử bằng `psql`. **Rationale**: không thêm thư viện.
  **Alternatives considered**: pgTAP.
