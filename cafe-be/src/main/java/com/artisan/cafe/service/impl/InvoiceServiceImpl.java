package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.dto.response.InvoiceResponse;
import com.artisan.cafe.dto.response.InvoiceSummaryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.PaymentRefundResponse;
import com.artisan.cafe.dto.response.PaymentResponse;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.InvoiceMapper;
import com.artisan.cafe.mapper.OrderMapper;
import com.artisan.cafe.mapper.PaymentMapper;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.Payment;
import com.artisan.cafe.model.PaymentRefund;
import com.artisan.cafe.repository.InvoiceReader;
import com.artisan.cafe.repository.OrderDiscountRepository;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.PaymentRefundRepository;
import com.artisan.cafe.repository.PaymentRepository;
import com.artisan.cafe.service.InvoiceService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InvoiceServiceImpl implements InvoiceService {

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final OrderDiscountRepository discounts;
    private final PaymentRepository payments;
    private final PaymentRefundRepository refunds;
    private final InvoiceReader reader;
    private final InvoiceMapper invoiceMapper;
    private final OrderMapper orderMapper;
    private final PaymentMapper paymentMapper;

    @Override
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public InvoiceResponse getByOrder(long orderId) {
        Order order = orders.findWithTableById(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        List<Payment> orderPayments = payments.findByOrderIdOrderByIdAsc(orderId);
        List<Long> paymentIds = orderPayments.stream().map(Payment::getId).toList();
        Map<Long, List<PaymentRefund>> refundsByPayment = paymentIds.isEmpty() ? Map.of()
                : refunds.findByPaymentIdInOrderByIdAsc(paymentIds).stream()
                .collect(Collectors.groupingBy(PaymentRefund::getPaymentId));

        long paidTotal = 0;
        long refundedTotal = 0;
        List<PaymentResponse> paymentResponses = new java.util.ArrayList<>(orderPayments.size());
        for (Payment p : orderPayments) {
            if (p.getStatus() == PaymentStatus.PAID || p.getStatus() == PaymentStatus.REFUNDED) {
                paidTotal += p.getAmount();
            }
            List<PaymentRefund> pRefunds = refundsByPayment.getOrDefault(p.getId(), List.of());
            for (PaymentRefund r : pRefunds) {
                refundedTotal += r.getAmount();
            }
            PaymentResponse pr = paymentMapper.toResponse(p);
            pr.setOrderStatus(order.getStatus());
            pr.setOrderPaymentStatus(order.getPaymentStatus());
            List<PaymentRefundResponse> refundResponses = paymentMapper.toRefundResponses(pRefunds);
            pr.setRefunds(refundResponses);
            paymentResponses.add(pr);
        }

        InvoiceResponse response = invoiceMapper.toInvoice(order);
        response.setItems(orderMapper.toItems(items.findByOrder(orderId)));
        response.setDiscounts(invoiceMapper.toDiscounts(discounts.findByOrderIdOrderByIdAsc(orderId)));
        response.setPayments(paymentResponses);
        response.setPaidTotal(paidTotal);
        response.setRefundedTotal(refundedTotal);
        response.setNetPaidTotal(paidTotal - refundedTotal);
        response.setRemainingAmount(Math.max(0, Math.subtractExact(order.getTotal(), paidTotal)));
        return response;
    }

    @Override
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public PageResponse<InvoiceSummaryResponse> list(String q, LocalDate date, int page, int size) {
        return reader.search(q, date, page, size);
    }
}
