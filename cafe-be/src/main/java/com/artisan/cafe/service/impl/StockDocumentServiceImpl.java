package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.StockDocumentKind;
import com.artisan.cafe.common.enums.StockDocumentStatus;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.PostStockDocumentRequest;
import com.artisan.cafe.dto.request.StockDocumentLineRequest;
import com.artisan.cafe.dto.request.StockDocumentRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.StockDocumentLineResponse;
import com.artisan.cafe.dto.response.StockDocumentResponse;
import com.artisan.cafe.dto.response.StockDocumentSummaryResponse;
import com.artisan.cafe.dto.response.WasteReportResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.InventoryMapper;
import com.artisan.cafe.model.Ingredient;
import com.artisan.cafe.model.PurchaseUnit;
import com.artisan.cafe.model.StockDocument;
import com.artisan.cafe.model.StockDocumentLine;
import com.artisan.cafe.model.Supplier;
import com.artisan.cafe.repository.IngredientRepository;
import com.artisan.cafe.repository.InventoryReader;
import com.artisan.cafe.repository.InventoryReader.LowStockAlertRow;
import com.artisan.cafe.repository.PurchaseUnitRepository;
import com.artisan.cafe.repository.SettingReader;
import com.artisan.cafe.repository.StockDocumentLineRepository;
import com.artisan.cafe.repository.StockDocumentRepository;
import com.artisan.cafe.repository.SupplierRepository;
import com.artisan.cafe.service.ApprovalService;
import com.artisan.cafe.service.CashTransactionWriter;
import com.artisan.cafe.service.CashTransactionWriter.WriteCommand;
import com.artisan.cafe.service.StockDocumentService;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockDocumentServiceImpl implements StockDocumentService {

    private static final String INVENTORY_TOPIC = "/topic/staff/inventory";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private final StockDocumentRepository documents;
    private final StockDocumentLineRepository linesRepo;
    private final IngredientRepository ingredients;
    private final PurchaseUnitRepository purchaseUnits;
    private final SupplierRepository suppliers;
    private final InventoryReader reader;
    private final SettingReader settings;
    private final CashTransactionWriter cashWriter;
    private final ApprovalService approvals;
    private final InventoryMapper mapper;
    private final AfterCommitPublisher publisher;
    private final EntityManager em;

    @Override
    @PreAuthorize("hasAnyAuthority('STOCK_MANAGE', 'KITCHEN_UPDATE')")
    public void requireCreateAccess() {
        // Kiểm quyền mức URL trước Idempotency.
    }

    @Override
    @PreAuthorize("hasAuthority('STOCK_MANAGE')")
    public void requireManage() {
        // Kiểm quyền mức URL trước Idempotency.
    }

    @Override
    @PreAuthorize("hasAuthority('STOCK_MANAGE')")
    public PageResponse<StockDocumentSummaryResponse> list(StockDocumentKind kind, StockDocumentStatus status,
                                                           LocalDate from, LocalDate to, int page, int size) {
        var found = reader.searchStockDocuments(kind, status, from, to, page, size);
        return new PageResponse<>(mapper.toDocSummaries(found.getItems()),
                found.getPage(), found.getSize(), found.getTotal());
    }

    @Override
    @PreAuthorize("hasAuthority('STOCK_MANAGE')")
    public StockDocumentResponse get(long id) {
        StockDocument doc = documents.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu kho"));
        return enrich(doc);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAnyAuthority('STOCK_MANAGE', 'KITCHEN_UPDATE')")
    public StockDocumentResponse create(StockDocumentRequest request) {
        long employeeId = requireEmployee();
        if (!hasAuthority("STOCK_MANAGE")) {
            approvals.consume(request.getApprovalToken(), "STOCK_MANAGE", "stock-document:create");
        }
        validateDocumentRequest(request);

        StockDocument doc = new StockDocument();
        doc.setKind(request.getKind());
        doc.setCreatedBy(employeeId);
        applyHeader(doc, request);
        documents.saveAndFlush(doc);

        List<StockDocumentLine> savedLines = new ArrayList<>(request.getLines().size());
        for (StockDocumentLineRequest lr : request.getLines()) {
            StockDocumentLine line = new StockDocumentLine();
            line.setDocumentId(doc.getId());
            applyLine(doc.getKind(), line, lr);
            savedLines.add(linesRepo.save(line));
        }
        linesRepo.flush();
        savedLines.forEach(em::refresh);
        em.refresh(doc);
        return enrich(doc);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('STOCK_MANAGE')")
    public StockDocumentResponse update(long id, StockDocumentRequest request) {
        StockDocument doc = documents.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu kho"));
        if (doc.getStatus() == StockDocumentStatus.POSTED || doc.getStatus() == StockDocumentStatus.CANCELLED) {
            throw new AppException(ErrorCode.STOCK_DOC_LOCKED, doc.getCode() + " đã chốt hoặc đã hủy");
        }
        if (doc.getKind() == StockDocumentKind.COUNT && doc.getStatus() != StockDocumentStatus.DRAFT) {
            throw new AppException(ErrorCode.STOCK_DOC_LOCKED, "Phiếu kiểm đã gửi; sửa sai bằng phiếu điều chỉnh có lý do");
        }
        if (doc.getKind() != request.getKind()) {
            throw new AppException(ErrorCode.STOCK_DOC_LOCKED, "Không đổi loại phiếu");
        }
        validateDocumentRequest(request);
        applyHeader(doc, request);

        List<StockDocumentLine> existing = linesRepo.findByDocumentIdOrderByIdAsc(id);
        Map<Long, StockDocumentLine> byId = new LinkedHashMap<>();
        existing.forEach(l -> byId.put(l.getId(), l));

        Set<Long> keptIds = new HashSet<>();
        List<StockDocumentLine> activeLines = new ArrayList<>();
        for (StockDocumentLineRequest lr : request.getLines()) {
            StockDocumentLine target;
            if (lr.getId() != null) {
                target = byId.get(lr.getId());
                if (target == null) {
                    throw new NotFoundException("Không tìm thấy dòng phiếu " + lr.getId());
                }
                keptIds.add(target.getId());
            } else {
                target = new StockDocumentLine();
                target.setDocumentId(id);
            }
            applyLine(doc.getKind(), target, lr);
            activeLines.add(linesRepo.save(target));
        }
        List<StockDocumentLine> toDelete = new ArrayList<>();
        for (StockDocumentLine old : existing) {
            if (!keptIds.contains(old.getId())) {
                toDelete.add(old);
            }
        }
        if (!toDelete.isEmpty()) {
            linesRepo.deleteAll(toDelete);
        }
        linesRepo.flush();
        em.flush();
        activeLines.forEach(em::refresh);
        em.refresh(doc);
        return enrich(doc);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('STOCK_MANAGE')")
    public StockDocumentResponse submit(long id) {
        StockDocument doc = documents.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu kho"));
        if (doc.getStatus() != StockDocumentStatus.DRAFT) {
            throw new AppException(ErrorCode.STOCK_DOC_LOCKED, "Chỉ gửi duyệt được phiếu nháp");
        }
        if (linesRepo.findByDocumentIdOrderByIdAsc(id).isEmpty()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Phiếu chưa có dòng nào");
        }
        doc.setStatus(StockDocumentStatus.SUBMITTED);
        em.flush();
        return enrich(doc);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('STOCK_MANAGE')")
    public StockDocumentResponse post(long id, PostStockDocumentRequest request) {
        long employeeId = requireEmployee();
        StockDocument doc = documents.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu kho"));
        if (doc.getStatus() == StockDocumentStatus.POSTED || doc.getStatus() == StockDocumentStatus.CANCELLED) {
            throw new AppException(ErrorCode.STOCK_DOC_LOCKED, doc.getCode() + " đã chốt hoặc đã hủy");
        }
        if (doc.getKind() != StockDocumentKind.RECEIPT && !hasAuthority("STOCK_APPROVE")) {
            throw new AccessDeniedException("Cần quyền STOCK_APPROVE để duyệt phiếu này");
        }

        doc.setApprovedBy(employeeId);
        doc.setStatus(StockDocumentStatus.POSTED);
        em.flush();
        em.refresh(doc);

        if (doc.getKind() == StockDocumentKind.RECEIPT && request != null && Boolean.TRUE.equals(request.getPayNow())) {
            long payAmount = request.getAmount() != null ? request.getAmount() : doc.getTotalAmount();
            if (payAmount <= 0 || payAmount > doc.getTotalAmount()) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Số tiền trả ngay không hợp lệ");
            }
            CashFund fund = request.getFund() == null ? CashFund.CASH : request.getFund();
            String note = request.getNote() != null && !request.getNote().isBlank()
                    ? request.getNote().trim()
                    : "Thanh toán phiếu nhập " + doc.getCode();
            cashWriter.write(new WriteCommand(
                    fund, CashDirection.OUT, "PURCHASE", payAmount,
                    request.getCashShiftId(), request.getRegister(),
                    doc.getSupplierId(), null, null, note, null));
        }

        List<StockDocumentLine> docLines = linesRepo.findByDocumentIdOrderByIdAsc(id);
        Set<Long> ingIds = docLines.stream().map(StockDocumentLine::getIngredientId).collect(Collectors.toSet());
        for (LowStockAlertRow alert : reader.findLowOrNegative(ingIds)) {
            publisher.publish(INVENTORY_TOPIC, alert.getIngredientId(), alert.getStockState());
        }
        return enrich(doc);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('STOCK_MANAGE')")
    public StockDocumentResponse cancel(long id) {
        StockDocument doc = documents.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu kho"));
        if (doc.getStatus() == StockDocumentStatus.POSTED || doc.getStatus() == StockDocumentStatus.CANCELLED) {
            throw new AppException(ErrorCode.STOCK_DOC_LOCKED, doc.getCode() + " đã chốt hoặc đã hủy");
        }
        doc.setStatus(StockDocumentStatus.CANCELLED);
        em.flush();
        return enrich(doc);
    }

    @Override
    @PreAuthorize("hasAuthority('STOCK_MANAGE')")
    public List<WasteReportResponse> wasteReport(YearMonth month) {
        YearMonth target = month == null ? YearMonth.now(BUSINESS_ZONE) : month;
        return mapper.toWasteReports(reader.wasteReport(target));
    }

    private void validateDocumentRequest(StockDocumentRequest request) {
        StockDocumentKind kind = request.getKind();
        if (kind == StockDocumentKind.RECEIPT || kind == StockDocumentKind.RETURN) {
            if (request.getSupplierId() == null || !suppliers.existsById(request.getSupplierId())) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Phiếu nhập/trả phải chọn nhà cung cấp hợp lệ");
            }
        }
        if ((kind == StockDocumentKind.WASTE || kind == StockDocumentKind.ADJUSTMENT)
                && (request.getReason() == null || request.getReason().isBlank())) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Phiếu hủy/điều chỉnh phải ghi nguyên nhân");
        }

        Set<Long> countIngs = new HashSet<>();
        for (StockDocumentLineRequest line : request.getLines()) {
            if (!ingredients.existsById(line.getIngredientId())) {
                throw new NotFoundException("Không tìm thấy nguyên liệu " + line.getIngredientId());
            }
            if (kind == StockDocumentKind.COUNT) {
                if (!countIngs.add(line.getIngredientId())) {
                    throw new AppException(ErrorCode.INVALID_INPUT,
                            "Một nguyên liệu không được xuất hiện hai dòng trong phiếu kiểm");
                }
                if (line.getActualQuantity() == null || line.getActualQuantity().compareTo(BigDecimal.ZERO) < 0) {
                    throw new AppException(ErrorCode.INVALID_INPUT, "Số thực tế kiểm kê không hợp lệ");
                }
            } else if (kind == StockDocumentKind.ADJUSTMENT) {
                if (line.getQuantity() == null || line.getQuantity().compareTo(BigDecimal.ZERO) == 0) {
                    throw new AppException(ErrorCode.INVALID_INPUT, "Số lượng điều chỉnh phải khác 0");
                }
            } else {
                if (line.getQuantity() == null || line.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                    throw new AppException(ErrorCode.INVALID_INPUT, "Số lượng phải lớn hơn 0");
                }
                if ((kind == StockDocumentKind.RECEIPT || kind == StockDocumentKind.RETURN)
                        && line.getUnitPrice() == null) {
                    throw new AppException(ErrorCode.INVALID_INPUT, "Phiếu nhập/trả phải nhập đơn giá");
                }
            }
        }
    }

    private static void applyHeader(StockDocument doc, StockDocumentRequest request) {
        doc.setSupplierId(request.getSupplierId());
        doc.setInvoiceNo(OrderItemAssembler.blankToNull(request.getInvoiceNo()));
        doc.setReason(OrderItemAssembler.blankToNull(request.getReason()));
        doc.setAttachmentUrl(OrderItemAssembler.blankToNull(request.getAttachmentUrl()));
        doc.setDueOn(request.getDueOn());
    }

    private static void applyLine(StockDocumentKind kind, StockDocumentLine line, StockDocumentLineRequest req) {
        line.setIngredientId(req.getIngredientId());
        line.setPurchaseUnitId(req.getPurchaseUnitId());
        line.setQuantity(kind == StockDocumentKind.COUNT ? BigDecimal.ZERO : req.getQuantity());
        line.setUnitPrice(req.getUnitPrice());
        line.setLotCode(OrderItemAssembler.blankToNull(req.getLotCode()));
        line.setExpiresOn(req.getExpiresOn());
        line.setActualQuantity(req.getActualQuantity());
        line.setReason(OrderItemAssembler.blankToNull(req.getReason()));
    }

    private StockDocumentResponse enrich(StockDocument doc) {
        StockDocumentResponse res = mapper.toDocResponse(doc);
        if (doc.getSupplierId() != null) {
            suppliers.findById(doc.getSupplierId()).map(Supplier::getName).ifPresent(res::setSupplierName);
        }
        List<StockDocumentLine> docLines = linesRepo.findByDocumentIdOrderByIdAsc(doc.getId());
        boolean count = doc.getKind() == StockDocumentKind.COUNT;
        boolean revealCount = count && (doc.getStatus() == StockDocumentStatus.SUBMITTED
                || doc.getStatus() == StockDocumentStatus.POSTED);
        if (count) {
            Long limit = settings.longValue("inventory.stocktake_loss_limit_percent").orElse(null);
            res.setLossLimitPercent(limit);
            if (revealCount) {
                setStocktakeLoss(res, docLines, limit);
            }
        }
        Set<Long> ingIds = docLines.stream().map(StockDocumentLine::getIngredientId).collect(Collectors.toSet());
        Map<Long, Ingredient> ingMap = ingIds.isEmpty() ? Map.of()
                : ingredients.findAllById(ingIds).stream().collect(Collectors.toMap(Ingredient::getId, i -> i));
        Set<Long> puIds = docLines.stream().map(StockDocumentLine::getPurchaseUnitId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, PurchaseUnit> puMap = puIds.isEmpty() ? Map.of()
                : purchaseUnits.findAllById(puIds).stream().collect(Collectors.toMap(PurchaseUnit::getId, p -> p));

        List<StockDocumentLineResponse> lineDtos = new ArrayList<>(docLines.size());
        for (StockDocumentLine l : docLines) {
            StockDocumentLineResponse dto = mapper.toLineResponse(l);
            if (count && !revealCount) {
                dto.setSystemQuantity(null);
            }
            Ingredient ing = ingMap.get(l.getIngredientId());
            if (ing != null) {
                dto.setIngredientCode(ing.getCode());
                dto.setIngredientName(ing.getName());
                dto.setUnit(ing.getUnit());
            }
            if (l.getPurchaseUnitId() != null) {
                PurchaseUnit pu = puMap.get(l.getPurchaseUnitId());
                if (pu != null) {
                    dto.setPurchaseUnitName(pu.getName());
                    dto.setPurchaseFactor(pu.getFactor());
                }
            }
            lineDtos.add(dto);
        }
        res.setLines(lineDtos);
        return res;
    }

    private static void setStocktakeLoss(StockDocumentResponse response, List<StockDocumentLine> lines, Long limit) {
        BigInteger systemValue = BigInteger.ZERO;
        BigInteger lossValue = BigInteger.ZERO;
        for (StockDocumentLine line : lines) {
            Long lineSystemValue = line.getCountSystemValue();
            if (lineSystemValue == null || line.getSystemQuantity() == null) {
                return; // Không dùng giá trị tồn hiện tại thay cho dữ liệu cũ.
            }
            if (lineSystemValue == 0) {
                continue;
            }
            BigDecimal systemQuantity = line.getSystemQuantity();
            BigDecimal shortage = systemQuantity.subtract(line.getActualQuantity()).max(BigDecimal.ZERO);
            // Định giá thiếu hụt theo tỷ phần của tồn, làm tròn từng dòng về VND nguyên (nửa lên).
            long lineLoss = BigDecimal.valueOf(lineSystemValue).multiply(shortage)
                    .divide(systemQuantity, 0, RoundingMode.HALF_UP).longValueExact();
            // Cộng VND nguyên với độ dài mở rộng để tổng của nhiều dòng không tràn long.
            systemValue = systemValue.add(BigInteger.valueOf(lineSystemValue));
            lossValue = lossValue.add(BigInteger.valueOf(lineLoss));
        }
        if (systemValue.signum() == 0) {
            return;
        }
        BigDecimal numerator = new BigDecimal(lossValue).multiply(ONE_HUNDRED);
        BigDecimal denominator = new BigDecimal(systemValue);
        // Hiển thị 2 số lẻ (nửa lên); so ngưỡng bằng phân số chính xác trước khi làm tròn tỷ lệ.
        response.setActualLossPercent(numerator.divide(denominator, 2, RoundingMode.HALF_UP));
        if (limit != null) {
            response.setOverLossLimit(numerator.compareTo(denominator.multiply(BigDecimal.valueOf(limit))) > 0);
        }
    }

    private static boolean hasAuthority(String authority) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> authority.equals(a.getAuthority()));
    }

    private static long requireEmployee() {
        return CurrentUser.employeeId().orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
    }
}
