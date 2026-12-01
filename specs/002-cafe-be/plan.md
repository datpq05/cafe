# Implementation Plan: Nền tảng backend cafe-be

**Branch**: `002-cafe-be` | **Date**: 2026-12-01 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-cafe-be/spec.md`

## Summary

Spring Boot dùng lại migration trong `database/`. Transaction manager khai báo người thao tác cho
PostgreSQL; ứng dụng kết nối bằng tài khoản mang vai trò `cafe_app`.

## Technical Context

**Language/Version**: Java 21

**Primary Dependencies**: Spring Boot 4.1.3, MapStruct 1.6.3, Lombok, springdoc 3.1.0, Apache POI 5.5.1

**Storage**: PostgreSQL 16, database `cafe_be` do Flyway quản lý

**Testing**: JUnit 5, MockMvc, Testcontainers

**Target Platform**: Docker; phát triển trên Windows

**Project Type**: web service

**Performance Goals**: không đặt mục tiêu riêng cho bài tập lớn

**Constraints**: DTO là class, không dùng record; ánh xạ bằng MapStruct

**Scale/Scope**: nền tảng, đăng nhập nhân viên, thực đơn, migration VNPAY

## Constitution Check

| Nguyên tắc | Kết quả | Cách đáp ứng |
|---|---|---|
| I. Tách nghiệp vụ | Đạt | Controller, service, repository tách lớp; trả DTO, không trả entity |
| II. Đúng tiền, truy vết | Đạt | Tiền là `long`; nhật ký database có người thao tác |
| III. Quy tắc bất biến | Đạt | Giữ quy tắc ở database, ánh xạ mã lỗi |
| IV. Kiểm thử | Đạt | Testcontainers trên PostgreSQL thật; kiểm thử SQL cho V10 |
| V. Quyền tối thiểu | Đạt | Hai tài khoản database, quyền kiểm tra ở máy chủ |
| VI. Trải nghiệm | Không áp dụng | Không có giao diện |

## Project Structure

```text
cafe-be/
├── pom.xml, mvnw, Dockerfile, README.md
└── src/main/java/com/artisan/cafe/
    ├── CafeBeApplication.java
    ├── common/enums/
    ├── configuration/, controller/
    ├── dto/request/, dto/response/
    ├── exception/, mapper/, model/, repository/
    ├── service/ (interface), service/impl/ (implementation)
    └── utils/, dev/
docker-compose.yml
database/migrations/V10__vnpay.sql
database/tests/07_vnpay.sql
```

**Structure Decision**: package theo tầng theo ROADMAP §4 (D19), service tách interface và implementation;
controller dùng `@RequestMapping` phân biệt tiền tố URL, không chia thư mục POS/admin.
Kiểm thử giữ package gốc `com.artisan.cafe` và `support/`; migration nằm ở một chỗ duy nhất là `database/`.

## Complexity Tracking

Không có vi phạm.
