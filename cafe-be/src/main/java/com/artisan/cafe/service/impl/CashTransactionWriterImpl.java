package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.repository.CashShiftRepository;
import com.artisan.cafe.service.CashTransactionWriter;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CashTransactionWriterImpl implements CashTransactionWriter {

    private static final String PAYMENTS_TOPIC = "/topic/staff/payments";

    private final JdbcClient jdbc;
    private final CashShiftRepository shifts;
    private final AfterCommitPublisher publisher;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CashTransactionEntry write(WriteCommand command) {
        long actor = CurrentUser.employeeId()
                .orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
        if (command.getAmount() <= 0) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Số tiền thu chi phải lớn hơn 0");
        }
        if (command.getNote() == null || command.getNote().isBlank()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Cần ghi diễn giải phiếu thu chi");
        }
        long categoryId = jdbc.sql("SELECT id FROM expense_categories WHERE code = :code")
                .param("code", command.getCategoryCode())
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhóm thu chi " + command.getCategoryCode()));

        Long shiftId = resolveShiftId(command);
        CashTransactionEntry entry = jdbc.sql("""
                INSERT INTO cash_transactions
                  (fund, direction, category_id, amount, cash_shift_id, supplier_id, employee_id, reverses_id, note, attachment_url, created_by)
                VALUES
                  (:fund, :dir, :catId, :amount, :shiftId, :supplierId, :employeeId, :reversesId, :note, :attachmentUrl, :actor)
                RETURNING id, code, business_date, created_at
                """)
                .param("fund", command.getFund().name())
                .param("dir", command.getDirection().name())
                .param("catId", categoryId)
                .param("amount", command.getAmount())
                .param("shiftId", shiftId, Types.BIGINT)
                .param("supplierId", command.getSupplierId(), Types.BIGINT)
                .param("employeeId", command.getEmployeeId(), Types.BIGINT)
                .param("reversesId", command.getReversesId(), Types.BIGINT)
                .param("note", command.getNote().trim())
                .param("attachmentUrl", OrderItemAssembler.blankToNull(command.getAttachmentUrl()), Types.VARCHAR)
                .param("actor", actor)
                .query((row, i) -> new CashTransactionEntry(
                        row.getLong("id"),
                        row.getString("code"),
                        row.getObject("business_date", LocalDate.class),
                        row.getObject("created_at", OffsetDateTime.class)))
                .single();

        publisher.publish(PAYMENTS_TOPIC, entry.getId(), command.getDirection().name());
        return entry;
    }

    private Long resolveShiftId(WriteCommand command) {
        if (command.getFund() != CashFund.CASH) {
            if (command.getCashShiftId() != null) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Chỉ phiếu tiền mặt mới gắn ca két");
            }
            return null;
        }
        if (command.getCashShiftId() != null) {
            return command.getCashShiftId();
        }
        if (command.getRegister() != null && !command.getRegister().isBlank()) {
            return shifts.findOpenForUpdate(command.getRegister().trim())
                    .orElseThrow(() -> new AppException(ErrorCode.CASH_SHIFT_CLOSED, "Chưa có ca két đang mở"))
                    .getId();
        }
        return null;
    }
}
