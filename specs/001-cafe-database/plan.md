# Implementation Plan: Cơ sở dữ liệu Artisan Cafe

**Branch**: `001-cafe-database` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/001-cafe-database/spec.md`

## Summary

Lược đồ PostgreSQL 16 bằng migration SQL theo quy ước Flyway để Spring Boot dùng lại. Bất biến về tiền,
kho, trạng thái và quyền sửa đặt ở ràng buộc và trigger; phép tính nghiệp vụ phức tạp để cho backend.

## Technical Context

**Language/Version**: SQL và PL/pgSQL trên PostgreSQL 16

**Primary Dependencies**: Docker Compose cho môi trường phát triển; extension `btree_gist`

**Storage**: PostgreSQL 16

**Testing**: script SQL chạy bằng `psql` (chốt TEST_FRAMEWORK cho tầng dữ liệu)

**Target Platform**: Linux container, phát triển trên Windows

**Project Type**: cơ sở dữ liệu cho web application

**Performance Goals**: dựng trống và nạp mẫu dưới 2 phút

**Constraints**: tiền `bigint` VND, thời điểm `timestamptz`, ngày kinh doanh theo `Asia/Ho_Chi_Minh`

**Scale/Scope**: một quán, khoảng 100 đơn mỗi ngày, 48 màn

## Constitution Check

| Nguyên tắc | Kết quả | Cách đáp ứng |
|---|---|---|
| I. Tách nghiệp vụ khỏi giao diện | Đạt | Không chạm FE; backend truy cập qua service |
| II. Đúng tiền, đúng kho | Đạt | `bigint`, sổ biến động chỉ thêm, khóa chứng từ đã chốt, nhật ký |
| III. Quy tắc bất biến | Đạt | CHECK và trigger chuyển trạng thái |
| IV. Kiểm thử | Đạt | Kiểm thử SQL cho đường đúng và đường bị từ chối |
| V. Quyền tối thiểu | Đạt | Vai trò `cafe_app`, chỉ lưu bản băm, quyền cần PIN |
| VI. Trải nghiệm | Không áp dụng | Tính năng không có giao diện |

## Project Structure

### Documentation (this feature)

```text
specs/001-cafe-database/
├── spec.md, plan.md, research.md, data-model.md, quickstart.md, tasks.md
├── contracts/database-contract.md
└── checklists/requirements.md
```

### Source Code (repository root)

```text
database/
├── docker-compose.yml
├── .env.example
├── run.ps1
├── migrations/V1..V9__*.sql
├── seed/seed.sql
└── tests/
```

**Structure Decision**: thư mục `database/` độc lập để FE và backend sau này cùng dùng.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| Trigger nghiệp vụ trong database | SC-001 yêu cầu chặn cả khi phần mềm gọi sai | Chỉ kiểm tra ở backend không chặn được script và lỗi đồng thời |
