package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Thành phần dùng chung ghi phiếu thu/chi vào {@code cash_transactions} cho 007, 009, 010. */
public interface CashTransactionWriter {

    CashTransactionEntry write(WriteCommand command);

    @Getter
    @AllArgsConstructor
    final class WriteCommand {
        private final CashFund fund;
        private final CashDirection direction;
        private final String categoryCode;
        private final long amount;
        private final Long cashShiftId;
        private final String register;
        private final Long supplierId;
        private final Long employeeId;
        private final Long reversesId;
        private final String note;
        private final String attachmentUrl;
    }

    @Getter
    @AllArgsConstructor
    final class CashTransactionEntry {
        private final long id;
        private final String code;
        private final LocalDate businessDate;
        private final OffsetDateTime createdAt;
    }
}
