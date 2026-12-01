package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.IngredientKind;
import com.artisan.cafe.common.enums.IngredientUnit;
import com.artisan.cafe.common.enums.StockDocumentKind;
import com.artisan.cafe.common.enums.StockDocumentStatus;
import com.artisan.cafe.common.enums.StockState;
import com.artisan.cafe.dto.response.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class InventoryReader {

    private final JdbcClient jdbc;

    public PageResponse<IngredientStatusRow> searchIngredients(StockState state, IngredientKind kind, String q,
                                                               int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, 100);
        String pattern = q == null || q.isBlank() ? null
                : "%" + q.trim().toLowerCase().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        String stateStr = state == null ? null : state.name();
        String kindStr = kind == null ? null : kind.name();

        String where = """
                WHERE (CAST(:state AS text) IS NULL OR stock_state = :state)
                  AND (CAST(:kind AS text) IS NULL OR kind = :kind)
                  AND (CAST(:q AS text) IS NULL OR lower(code) LIKE :q ESCAPE '!' OR lower(name) LIKE :q ESCAPE '!')
                """;
        long total = jdbc.sql("SELECT count(*) FROM v_stock_status " + where)
                .param("state", stateStr, Types.VARCHAR)
                .param("kind", kindStr, Types.VARCHAR)
                .param("q", pattern, Types.VARCHAR)
                .query(Long.class).single();

        List<IngredientStatusRow> rows = jdbc.sql("""
                SELECT id, code, name, kind, unit, on_hand, stock_value, last_unit_cost, unit_cost,
                       min_stock, waste_limit_percent, is_active, next_expiry, stock_state
                FROM v_stock_status
                """ + where + " ORDER BY id LIMIT :limit OFFSET :offset")
                .param("state", stateStr, Types.VARCHAR)
                .param("kind", kindStr, Types.VARCHAR)
                .param("q", pattern, Types.VARCHAR)
                .param("limit", safeSize)
                .param("offset", safePage * safeSize)
                .query(InventoryReader::mapStatusRow)
                .list();
        return new PageResponse<>(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), total), rows);
    }

    public Optional<IngredientStatusRow> findIngredientStatus(long id) {
        return jdbc.sql("""
                SELECT id, code, name, kind, unit, on_hand, stock_value, last_unit_cost, unit_cost,
                       min_stock, waste_limit_percent, is_active, next_expiry, stock_state
                FROM v_stock_status WHERE id = :id
                """)
                .param("id", id)
                .query(InventoryReader::mapStatusRow)
                .optional();
    }

    public boolean hasMovements(long ingredientId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM stock_movements WHERE ingredient_id = :id)")
                .param("id", ingredientId)
                .query(Boolean.class).single();
    }

    public MovementHistoryResult findMovements(long ingredientId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, 100);
        var sumRow = jdbc.sql("""
                SELECT count(*) AS cnt,
                       coalesce(sum(quantity), 0) AS total_qty,
                       coalesce(sum(value), 0) AS total_val
                FROM stock_movements WHERE ingredient_id = :id
                """)
                .param("id", ingredientId)
                .query((row, i) -> new MovementTotals(
                        row.getLong("cnt"),
                        row.getBigDecimal("total_qty"),
                        row.getLong("total_val")))
                .single();
        List<MovementRow> items = jdbc.sql("""
                SELECT id, kind, quantity, value, order_item_id, document_line_id, created_by, created_at
                FROM stock_movements WHERE ingredient_id = :id
                ORDER BY created_at DESC, id DESC
                LIMIT :limit OFFSET :offset
                """)
                .param("id", ingredientId)
                .param("limit", safeSize)
                .param("offset", safePage * safeSize)
                .query((row, i) -> new MovementRow(
                        row.getLong("id"),
                        row.getString("kind"),
                        row.getBigDecimal("quantity"),
                        row.getLong("value"),
                        row.getObject("order_item_id", Long.class),
                        row.getObject("document_line_id", Long.class),
                        row.getObject("created_by", Long.class),
                        row.getObject("created_at", OffsetDateTime.class)))
                .list();
        return new MovementHistoryResult(
                new PageResponse<>(new PageImpl<>(items, PageRequest.of(safePage, safeSize), sumRow.totalCount), items),
                sumRow.totalQty,
                sumRow.totalValue);
    }

    public List<SuggestionRow> findReorderSuggestions() {
        return jdbc.sql("""
                SELECT g.id, g.code, g.name, g.unit, g.on_hand, g.min_stock,
                       coalesce((SELECT -sum(m.quantity) FROM stock_movements m
                                 WHERE m.ingredient_id = g.id AND m.kind = 'SALE'
                                   AND m.created_at >= now() - interval '7 days'), 0) AS usage_7d,
                       pu.id AS purchase_unit_id, pu.name AS purchase_unit_name, pu.factor
                FROM ingredients g
                LEFT JOIN LATERAL (
                  SELECT id, name, factor FROM purchase_units
                  WHERE ingredient_id = g.id ORDER BY factor DESC, id ASC LIMIT 1
                ) pu ON true
                WHERE g.is_active = true
                ORDER BY g.id
                """)
                .query((row, i) -> {
                    BigDecimal onHand = row.getBigDecimal("on_hand");
                    BigDecimal minStock = row.getBigDecimal("min_stock");
                    BigDecimal usage7d = row.getBigDecimal("usage_7d");
                    BigDecimal neededBase = usage7d.add(minStock).subtract(onHand);
                    if (neededBase.compareTo(BigDecimal.ZERO) <= 0) {
                        neededBase = BigDecimal.ZERO;
                    }
                    BigDecimal factor = row.getBigDecimal("factor");
                    BigDecimal suggestedPurchaseQty = neededBase.compareTo(BigDecimal.ZERO) == 0
                            ? BigDecimal.ZERO
                            : (factor == null || factor.compareTo(BigDecimal.ZERO) <= 0
                                    ? neededBase.setScale(0, RoundingMode.CEILING)
                                    : neededBase.divide(factor, 0, RoundingMode.CEILING));
                    return new SuggestionRow(
                            row.getLong("id"),
                            row.getString("code"),
                            row.getString("name"),
                            IngredientUnit.valueOf(row.getString("unit")),
                            onHand,
                            minStock,
                            usage7d,
                            neededBase,
                            row.getObject("purchase_unit_id", Long.class),
                            row.getString("purchase_unit_name"),
                            factor,
                            suggestedPurchaseQty);
                })
                .list();
    }

    public PageResponse<StockDocSummaryRow> searchStockDocuments(StockDocumentKind kind, StockDocumentStatus status,
                                                                 LocalDate from, LocalDate to, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, 100);
        String kindStr = kind == null ? null : kind.name();
        String statusStr = status == null ? null : status.name();
        Date fromDate = from == null ? null : Date.valueOf(from);
        Date toDate = to == null ? null : Date.valueOf(to);

        String where = """
                WHERE (CAST(:kind AS text) IS NULL OR d.kind = :kind)
                  AND (CAST(:status AS text) IS NULL OR d.status = :status)
                  AND (CAST(:fromDate AS date) IS NULL OR business_date(d.created_at) >= CAST(:fromDate AS date))
                  AND (CAST(:toDate AS date) IS NULL OR business_date(d.created_at) <= CAST(:toDate AS date))
                """;
        long total = jdbc.sql("SELECT count(*) FROM stock_documents d " + where)
                .param("kind", kindStr, Types.VARCHAR)
                .param("status", statusStr, Types.VARCHAR)
                .param("fromDate", fromDate, Types.DATE)
                .param("toDate", toDate, Types.DATE)
                .query(Long.class).single();

        List<StockDocSummaryRow> rows = jdbc.sql("""
                SELECT d.id, d.code, d.kind, d.status, d.supplier_id, s.name AS supplier_name,
                       d.invoice_no, d.reason, d.total_amount, d.created_by, d.approved_by,
                       d.posted_at, d.due_on, d.created_at
                FROM stock_documents d
                LEFT JOIN suppliers s ON s.id = d.supplier_id
                """ + where + " ORDER BY d.created_at DESC, d.id DESC LIMIT :limit OFFSET :offset")
                .param("kind", kindStr, Types.VARCHAR)
                .param("status", statusStr, Types.VARCHAR)
                .param("fromDate", fromDate, Types.DATE)
                .param("toDate", toDate, Types.DATE)
                .param("limit", safeSize)
                .param("offset", safePage * safeSize)
                .query((row, i) -> new StockDocSummaryRow(
                        row.getLong("id"),
                        row.getString("code"),
                        StockDocumentKind.valueOf(row.getString("kind")),
                        StockDocumentStatus.valueOf(row.getString("status")),
                        row.getObject("supplier_id", Long.class),
                        row.getString("supplier_name"),
                        row.getString("invoice_no"),
                        row.getString("reason"),
                        row.getLong("total_amount"),
                        row.getLong("created_by"),
                        row.getObject("approved_by", Long.class),
                        row.getObject("posted_at", OffsetDateTime.class),
                        row.getObject("due_on", LocalDate.class),
                        row.getObject("created_at", OffsetDateTime.class)))
                .list();
        return new PageResponse<>(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), total), rows);
    }

    public List<SupplierDebtRow> findSupplierDebts() {
        return jdbc.sql("""
                SELECT s.id, s.name, s.phone, s.tax_code, s.supplies, s.payment_term_days, s.is_active,
                       d.debt, d.next_due
                FROM suppliers s
                JOIN v_supplier_debt d ON d.id = s.id
                ORDER BY s.id
                """)
                .query((row, i) -> new SupplierDebtRow(
                        row.getLong("id"),
                        row.getString("name"),
                        row.getString("phone"),
                        row.getString("tax_code"),
                        row.getString("supplies"),
                        row.getInt("payment_term_days"),
                        row.getBoolean("is_active"),
                        row.getLong("debt"),
                        row.getObject("next_due", LocalDate.class)))
                .list();
    }

    public List<WasteReportRow> wasteReport(YearMonth month) {
        LocalDate monthStart = month.atDay(1);
        return jdbc.sql("""
                SELECT g.id, g.code, g.name, g.unit, g.waste_limit_percent,
                       coalesce(-sum(m.quantity) FILTER (WHERE m.kind = 'WASTE'), 0) AS waste_qty,
                       coalesce(-sum(m.value) FILTER (WHERE m.kind = 'WASTE'), 0)::bigint AS waste_val,
                       coalesce(-sum(m.quantity) FILTER (WHERE m.kind = 'COUNT' AND m.quantity < 0), 0) AS shortage_qty,
                       coalesce(-sum(m.value) FILTER (WHERE m.kind = 'COUNT' AND m.quantity < 0), 0)::bigint AS shortage_val,
                       coalesce(-sum(m.quantity) FILTER (WHERE m.kind = 'SALE'), 0) AS sale_qty
                FROM ingredients g
                LEFT JOIN stock_movements m ON m.ingredient_id = g.id
                  AND date_trunc('month', business_date(m.created_at))::date = :monthStart
                GROUP BY g.id, g.code, g.name, g.unit, g.waste_limit_percent
                HAVING coalesce(-sum(m.quantity) FILTER (WHERE m.kind = 'WASTE'), 0) > 0
                    OR coalesce(-sum(m.quantity) FILTER (WHERE m.kind = 'COUNT' AND m.quantity < 0), 0) > 0
                    OR coalesce(-sum(m.quantity) FILTER (WHERE m.kind = 'SALE'), 0) > 0
                ORDER BY g.id
                """)
                .param("monthStart", Date.valueOf(monthStart))
                .query((row, i) -> {
                    BigDecimal wasteQty = row.getBigDecimal("waste_qty");
                    BigDecimal shortageQty = row.getBigDecimal("shortage_qty");
                    BigDecimal saleQty = row.getBigDecimal("sale_qty");
                    BigDecimal limitPct = row.getBigDecimal("waste_limit_percent");
                    BigDecimal totalLoss = wasteQty.add(shortageQty);
                    BigDecimal lossPct;
                    boolean overLimit;
                    if (saleQty.compareTo(BigDecimal.ZERO) > 0) {
                        lossPct = totalLoss.multiply(BigDecimal.valueOf(100))
                                .divide(saleQty, 2, RoundingMode.HALF_UP);
                        overLimit = lossPct.compareTo(limitPct) > 0;
                    } else {
                        lossPct = totalLoss.compareTo(BigDecimal.ZERO) > 0
                                ? BigDecimal.valueOf(100).setScale(2)
                                : BigDecimal.ZERO.setScale(2);
                        overLimit = totalLoss.compareTo(BigDecimal.ZERO) > 0;
                    }
                    return new WasteReportRow(
                            row.getLong("id"),
                            row.getString("code"),
                            row.getString("name"),
                            IngredientUnit.valueOf(row.getString("unit")),
                            limitPct,
                            wasteQty,
                            row.getLong("waste_val"),
                            shortageQty,
                            row.getLong("shortage_val"),
                            saleQty,
                            lossPct,
                            overLimit);
                })
                .list();
    }

    public List<LowStockAlertRow> findLowOrNegative(Collection<Long> ingredientIds) {
        if (ingredientIds == null || ingredientIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT id, stock_state FROM v_stock_status
                WHERE id IN (:ids) AND is_active = true AND stock_state IN ('LOW', 'NEGATIVE')
                ORDER BY id
                """)
                .param("ids", ingredientIds)
                .query((row, i) -> new LowStockAlertRow(row.getLong("id"), row.getString("stock_state")))
                .list();
    }

    private static IngredientStatusRow mapStatusRow(java.sql.ResultSet row, int idx) throws java.sql.SQLException {
        return new IngredientStatusRow(
                row.getLong("id"),
                row.getString("code"),
                row.getString("name"),
                IngredientKind.valueOf(row.getString("kind")),
                IngredientUnit.valueOf(row.getString("unit")),
                row.getBigDecimal("on_hand"),
                row.getLong("stock_value"),
                row.getBigDecimal("last_unit_cost"),
                row.getBigDecimal("unit_cost"),
                row.getBigDecimal("min_stock"),
                row.getBigDecimal("waste_limit_percent"),
                row.getBoolean("is_active"),
                row.getObject("next_expiry", LocalDate.class),
                StockState.valueOf(row.getString("stock_state")));
    }

    @Getter
    @AllArgsConstructor
    public static final class IngredientStatusRow {
        private final long id;
        private final String code;
        private final String name;
        private final IngredientKind kind;
        private final IngredientUnit unit;
        private final BigDecimal onHand;
        private final long stockValue;
        private final BigDecimal lastUnitCost;
        private final BigDecimal unitCost;
        private final BigDecimal minStock;
        private final BigDecimal wasteLimitPercent;
        private final boolean active;
        private final LocalDate nextExpiry;
        private final StockState stockState;
    }

    @Getter
    @AllArgsConstructor
    public static final class MovementRow {
        private final long id;
        private final String kind;
        private final BigDecimal quantity;
        private final long value;
        private final Long orderItemId;
        private final Long documentLineId;
        private final Long createdBy;
        private final OffsetDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    private static final class MovementTotals {
        private final long totalCount;
        private final BigDecimal totalQty;
        private final long totalValue;
    }

    @Getter
    @AllArgsConstructor
    public static final class MovementHistoryResult {
        private final PageResponse<MovementRow> page;
        private final BigDecimal totalQuantity;
        private final long totalValue;
    }

    @Getter
    @AllArgsConstructor
    public static final class SuggestionRow {
        private final long ingredientId;
        private final String code;
        private final String name;
        private final IngredientUnit unit;
        private final BigDecimal onHand;
        private final BigDecimal minStock;
        private final BigDecimal usage7d;
        private final BigDecimal neededBaseQty;
        private final Long purchaseUnitId;
        private final String purchaseUnitName;
        private final BigDecimal purchaseFactor;
        private final BigDecimal suggestedPurchaseQty;
    }

    @Getter
    @AllArgsConstructor
    public static final class StockDocSummaryRow {
        private final long id;
        private final String code;
        private final StockDocumentKind kind;
        private final StockDocumentStatus status;
        private final Long supplierId;
        private final String supplierName;
        private final String invoiceNo;
        private final String reason;
        private final long totalAmount;
        private final long createdBy;
        private final Long approvedBy;
        private final OffsetDateTime postedAt;
        private final LocalDate dueOn;
        private final OffsetDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    public static final class SupplierDebtRow {
        private final long id;
        private final String name;
        private final String phone;
        private final String taxCode;
        private final String supplies;
        private final int paymentTermDays;
        private final boolean active;
        private final long debt;
        private final LocalDate nextDue;
    }

    @Getter
    @AllArgsConstructor
    public static final class WasteReportRow {
        private final long ingredientId;
        private final String code;
        private final String name;
        private final IngredientUnit unit;
        private final BigDecimal wasteLimitPercent;
        private final BigDecimal wasteQty;
        private final long wasteValue;
        private final BigDecimal countShortageQty;
        private final long countShortageValue;
        private final BigDecimal salesUsedQty;
        private final BigDecimal lossPercent;
        private final boolean overLimit;
    }

    @Getter
    @AllArgsConstructor
    public static final class LowStockAlertRow {
        private final long ingredientId;
        private final String stockState;
    }
}
