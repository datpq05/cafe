package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.dto.request.SupplierPaymentRequest;
import com.artisan.cafe.dto.request.SupplierRequest;
import com.artisan.cafe.dto.response.SupplierDebtResponse;
import com.artisan.cafe.dto.response.SupplierPaymentResponse;
import com.artisan.cafe.dto.response.SupplierResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.InventoryMapper;
import com.artisan.cafe.model.Supplier;
import com.artisan.cafe.repository.InventoryReader;
import com.artisan.cafe.repository.SupplierRepository;
import com.artisan.cafe.service.CashTransactionWriter;
import com.artisan.cafe.service.CashTransactionWriter.WriteCommand;
import com.artisan.cafe.service.SupplierService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@PreAuthorize("hasAuthority('STOCK_MANAGE')")
public class SupplierServiceImpl implements SupplierService {

    private final SupplierRepository suppliers;
    private final InventoryReader reader;
    private final CashTransactionWriter cashWriter;
    private final InventoryMapper mapper;

    @Override
    public void requireManage() {
        // Kiểm quyền trước Idempotency.
    }

    @Override
    public List<SupplierResponse> list() {
        return mapper.toSuppliers(suppliers.findAllByOrderByIdAsc());
    }

    @Override
    @Transactional
    public SupplierResponse create(SupplierRequest request) {
        Supplier supplier = new Supplier();
        apply(supplier, request);
        suppliers.saveAndFlush(supplier);
        return mapper.toSupplier(supplier);
    }

    @Override
    @Transactional
    public SupplierResponse update(long id, SupplierRequest request) {
        Supplier supplier = suppliers.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhà cung cấp"));
        apply(supplier, request);
        suppliers.saveAndFlush(supplier);
        return mapper.toSupplier(supplier);
    }

    @Override
    public List<SupplierDebtResponse> debts() {
        return mapper.toSupplierDebts(reader.findSupplierDebts());
    }

    @Override
    @Transactional
    public SupplierPaymentResponse pay(long supplierId, SupplierPaymentRequest request) {
        if (!suppliers.existsById(supplierId)) {
            throw new NotFoundException("Không tìm thấy nhà cung cấp");
        }
        String register = request.getFund() == CashFund.CASH && request.getCashShiftId() == null
                ? CashShiftServiceImpl.normalizeRegister(request.getRegister())
                : request.getRegister();
        long currentDebt = reader.findSupplierDebts().stream()
                .filter(d -> d.getId() == supplierId)
                .mapToLong(InventoryReader.SupplierDebtRow::getDebt)
                .findFirst()
                .orElse(0L);
        if (request.getAmount() > currentDebt) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Số tiền trả vượt quá công nợ hiện tại");
        }

        var entry = cashWriter.write(new WriteCommand(
                request.getFund(), CashDirection.OUT, "PURCHASE", request.getAmount(),
                request.getCashShiftId(), register, supplierId, null, null, request.getNote(), null));
        long remaining = currentDebt - request.getAmount();
        return new SupplierPaymentResponse(
                entry.getId(), entry.getCode(), supplierId, request.getAmount(),
                request.getFund(), remaining, entry.getBusinessDate(), entry.getCreatedAt());
    }

    private static void apply(Supplier s, SupplierRequest request) {
        s.setName(request.getName().trim());
        s.setPhone(OrderItemAssembler.blankToNull(request.getPhone()));
        s.setTaxCode(OrderItemAssembler.blankToNull(request.getTaxCode()));
        s.setSupplies(OrderItemAssembler.blankToNull(request.getSupplies()));
        s.setPaymentTermDays(request.getPaymentTermDays());
        s.setActive(!Boolean.FALSE.equals(request.getActive()));
    }
}
