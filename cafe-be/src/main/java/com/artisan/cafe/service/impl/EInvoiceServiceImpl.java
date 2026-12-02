package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.EInvoiceStatus;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.dto.request.AdjustEInvoiceRequest;
import com.artisan.cafe.dto.request.CreateEInvoiceRequest;
import com.artisan.cafe.dto.request.RetryEInvoiceRequest;
import com.artisan.cafe.dto.response.EInvoiceResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.model.EInvoice;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.repository.EInvoiceRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.CustomerRepository;
import com.artisan.cafe.service.EInvoiceService;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EInvoiceServiceImpl implements EInvoiceService {

    private static final Pattern TAX_CODE = Pattern.compile("^(\\d{10}|\\d{13})$");

    private final EInvoiceRepository repo;
    private final JdbcClient jdbc;
    private final OrderRepository orders;
    private final CustomerRepository customers;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<EInvoiceResponse> list(EInvoiceStatus status, Long orderId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<EInvoice> result = repo.search(status, orderId, PageRequest.of(safePage, safeSize));
        List<EInvoiceResponse> items = result.getContent().stream().map(EInvoiceServiceImpl::toResponse).toList();
        return new PageResponse<>(result, items);
    }

    @Override
    @Transactional
    public EInvoiceResponse requestForOrder(long orderId, CreateEInvoiceRequest request) {
        String paymentStatus = jdbc.sql("SELECT payment_status FROM orders WHERE id = :id")
                .param("id", orderId)
                .query(String.class)
                .optional()
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn " + orderId));
        if (!"PAID".equals(paymentStatus) && !"REFUNDED".equals(paymentStatus)) {
            throw new AppException(ErrorCode.PAYMENT_REQUIRED, "Đơn chưa thanh toán, chưa lập được hóa đơn");
        }
        if (repo.existsByOrderIdAndAdjustsIdIsNull(orderId)) {
            throw new AppException(ErrorCode.EINVOICE_ALREADY_EXISTS, "Đơn đã có yêu cầu hóa đơn");
        }

        long amount = netOrderAmount(orderId);
        EInvoice entity = new EInvoice();
        entity.setOrderId(orderId);
        entity.setStatus(EInvoiceStatus.PENDING);
        entity.setAmount(amount);
        orders.findById(orderId).map(Order::getCustomerId)
                .flatMap(customers::findById).ifPresent(customer -> {
                    entity.setBuyerName(customer.getCompanyName());
                    entity.setBuyerTaxCode(customer.getTaxCode());
                    entity.setBuyerEmail(customer.getInvoiceEmail() == null
                            ? customer.getEmail() : customer.getInvoiceEmail());
                    entity.setBuyerAddress(customer.getAddress());
                });
        if (request != null) {
            if (request.getBuyerName() != null) {
                entity.setBuyerName(blankToNull(request.getBuyerName()));
            }
            if (request.getBuyerTaxCode() != null) {
                entity.setBuyerTaxCode(blankToNull(request.getBuyerTaxCode()));
            }
            if (request.getBuyerEmail() != null) {
                entity.setBuyerEmail(blankToNull(request.getBuyerEmail()));
            }
            if (request.getBuyerAddress() != null) {
                entity.setBuyerAddress(blankToNull(request.getBuyerAddress()));
            }
        }
        return toResponse(repo.saveAndFlush(entity));
    }

    @Override
    @Transactional
    public EInvoiceResponse retry(long id, RetryEInvoiceRequest request) {
        EInvoice entity = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hóa đơn " + id));
        if (entity.getStatus() != EInvoiceStatus.ERROR) {
            throw new AppException(ErrorCode.EINVOICE_INVALID_STATE,
                    "Chỉ hóa đơn trạng thái ERROR mới gửi lại được");
        }
        if (request != null) {
            if (request.getBuyerName() != null) {
                entity.setBuyerName(blankToNull(request.getBuyerName()));
            }
            if (request.getBuyerTaxCode() != null) {
                entity.setBuyerTaxCode(blankToNull(request.getBuyerTaxCode()));
            }
            if (request.getBuyerEmail() != null) {
                entity.setBuyerEmail(blankToNull(request.getBuyerEmail()));
            }
        }
        entity.setStatus(EInvoiceStatus.PENDING);
        entity.setErrorMessage(null);
        return toResponse(repo.saveAndFlush(entity));
    }

    @Override
    @Transactional
    public EInvoiceResponse adjust(long id, AdjustEInvoiceRequest request) {
        EInvoice original = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hóa đơn " + id));
        if (original.getStatus() != EInvoiceStatus.ISSUED) {
            throw new AppException(ErrorCode.EINVOICE_INVALID_STATE,
                    "Chỉ hóa đơn đã phát hành (ISSUED) mới lập điều chỉnh được");
        }
        original.setStatus(EInvoiceStatus.ADJUSTED);
        repo.saveAndFlush(original);

        EInvoice replacement = new EInvoice();
        replacement.setOrderId(original.getOrderId());
        replacement.setAdjustsId(original.getId());
        replacement.setStatus(EInvoiceStatus.PENDING);
        replacement.setAmount(netOrderAmount(original.getOrderId()));
        replacement.setBuyerName(request != null && request.getBuyerName() != null
                ? blankToNull(request.getBuyerName()) : original.getBuyerName());
        replacement.setBuyerTaxCode(request != null && request.getBuyerTaxCode() != null
                ? blankToNull(request.getBuyerTaxCode()) : original.getBuyerTaxCode());
        replacement.setBuyerEmail(request != null && request.getBuyerEmail() != null
                ? blankToNull(request.getBuyerEmail()) : original.getBuyerEmail());
        replacement.setBuyerAddress(original.getBuyerAddress());
        return toResponse(repo.saveAndFlush(replacement));
    }

    @Override
    @Transactional
    public int processPending() {
        List<EInvoice> pending = repo.findByStatusOrderByIdAsc(EInvoiceStatus.PENDING);
        int processed = 0;
        for (EInvoice inv : pending) {
            String taxCode = inv.getBuyerTaxCode();
            if (taxCode != null && !TAX_CODE.matcher(taxCode).matches()) {
                inv.setStatus(EInvoiceStatus.ERROR);
                inv.setErrorMessage("Mã số thuế phải gồm 10 hoặc 13 chữ số");
            } else {
                String suffix = String.format("%08d", inv.getId());
                inv.setStatus(EInvoiceStatus.ISSUED);
                inv.setInvoiceNumber("MP" + suffix);
                inv.setTaxAuthorityCode("MP-CQT-" + suffix);
                inv.setErrorMessage(null);
                inv.setIssuedAt(OffsetDateTime.now());
            }
            repo.save(inv);
            processed++;
        }
        return processed;
    }

    private long netOrderAmount(long orderId) {
        Long amount = jdbc.sql("SELECT coalesce(net_revenue, 0)::bigint FROM v_order_revenue WHERE order_id = :id")
                .param("id", orderId)
                .query(Long.class)
                .optional()
                .orElse(0L);
        return Math.max(amount, 0L);
    }

    private static EInvoiceResponse toResponse(EInvoice e) {
        EInvoiceResponse r = new EInvoiceResponse();
        r.setSimulated(true);
        r.setLabel("Mô phỏng");
        r.setId(e.getId());
        r.setOrderId(e.getOrderId());
        r.setAdjustsId(e.getAdjustsId());
        r.setStatus(e.getStatus());
        r.setInvoiceNumber(e.getInvoiceNumber());
        r.setTaxAuthorityCode(e.getTaxAuthorityCode());
        r.setBuyerName(e.getBuyerName());
        r.setBuyerTaxCode(e.getBuyerTaxCode());
        r.setBuyerEmail(e.getBuyerEmail());
        r.setBuyerAddress(e.getBuyerAddress());
        r.setAmount(e.getAmount());
        r.setErrorMessage(e.getErrorMessage());
        r.setIssuedAt(e.getIssuedAt());
        r.setCreatedAt(e.getCreatedAt());
        return r;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
