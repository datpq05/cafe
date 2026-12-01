# Tasks: Kho hàng và nhà cung cấp

**Input**: `specs/007-inventory/`. **Tests**: bắt buộc.

## Phase 1: Foundational

- [X] T001 Interface `service/CashTransactionWriter.java`, implementation `service/impl/CashTransactionWriterImpl.java` và kiểm thử

## Phase 2: User Story 1 (P1) 🎯 MVP

- [X] T002 [US1] Kiểm thử `IngredientTests.java`
- [X] T003 [US1] Nguyên liệu, đơn vị nhập, biến động trong `model/`, `repository/`, `mapper/`, `dto/request/`, `dto/response/`, `controller/`, interface `service/` và implementation `service/impl/`

## Phase 3: User Story 2 (P1)

- [X] T004 [US2] Kiểm thử `ReceiptTests.java` với số trên canvas
- [X] T005 [US2] Interface `service/StockDocumentService.java`, implementation `service/impl/StockDocumentServiceImpl.java` nhập, trả
- [X] T006 [US2] Interface `service/SupplierService.java`, implementation `service/impl/SupplierServiceImpl.java`, controller và dữ liệu nhà cung cấp theo tầng, công nợ, gợi ý nhập

## Phase 4: User Story 3 (P2)

- [X] T007 [US3] Kiểm thử `StocktakeTests.java`
- [X] T008 [US3] Kiểm, hủy, điều chỉnh, báo cáo hao hụt

## Phase 5: Polish

- [X] T009 Cảnh báo realtime tồn thấp; chạy toàn bộ kiểm thử
