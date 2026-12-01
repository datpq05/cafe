package com.artisan.cafe;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.StaffAuthentication;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.service.CashTransactionWriter;
import com.artisan.cafe.service.CashTransactionWriter.WriteCommand;
import com.artisan.cafe.support.Fixtures;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CashTransactionWriterTests extends OrderTestBase {

    @Autowired
    CashTransactionWriter writer;
    @Autowired
    PlatformTransactionManager txManager;

    private TransactionTemplate tx;
    private long supplierId;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        tx = new TransactionTemplate(txManager);
        supplierId = fixtures.supplier(Fixtures.unique("CTW-NCC"));
    }

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ghiPhieuChiTienMatTuCaMoVaChuyenKhoanNhaCungCap() {
        SecurityContextHolder.getContext().setAuthentication(
                new StaffAuthentication(cashierId, List.of(new SimpleGrantedAuthority("STOCK_MANAGE"))));

        String reg = Fixtures.unique("CTW");
        long shiftId = fixtures.openCashShift(cashierId, reg, 500_000);

        var cashEntry = tx.execute(status -> writer.write(new WriteCommand(
                CashFund.CASH, CashDirection.OUT, "PURCHASE", 150_000,
                shiftId, null, supplierId, null, null, "Trả tiền mặt NCC", null)));
        assertThat(cashEntry.getCode()).startsWith("TC-");

        var bankEntry = tx.execute(status -> writer.write(new WriteCommand(
                CashFund.BANK, CashDirection.OUT, "PURCHASE", 300_000,
                null, null, supplierId, null, null, "Chuyển khoản NCC", null)));
        assertThat(bankEntry.getCode()).startsWith("TC-");

        // Dùng register chưa mở ca -> 409 CASH_SHIFT_CLOSED
        assertThatThrownBy(() -> tx.execute(status -> writer.write(new WriteCommand(
                CashFund.CASH, CashDirection.OUT, "PURCHASE", 50_000,
                null, Fixtures.unique("NO-SHIFT"), supplierId, null, null, "Thiếu ca", null))))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getCode())
                .isEqualTo(ErrorCode.CASH_SHIFT_CLOSED);

        // Chốt ca khác để test truyền cashShiftId đã đóng -> DB trigger CASH_SHIFT_CLOSED
        long closedShift = fixtures.openCashShift(cashierId, Fixtures.unique("CLOSED"), 100_000);
        owner.sql("UPDATE cash_shifts SET status = 'CLOSED', closed_by = ?, counted_cash = 100000 WHERE id = ?")
                .param(cashierId).param(closedShift).update();
        assertThatThrownBy(() -> tx.execute(status -> writer.write(new WriteCommand(
                CashFund.CASH, CashDirection.OUT, "PURCHASE", 50_000,
                closedShift, null, supplierId, null, null, "Ca đã chốt", null))))
                .isInstanceOf(DataAccessException.class);
    }
}
