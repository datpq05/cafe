package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.IngredientResponse;
import com.artisan.cafe.dto.response.IngredientSuggestionResponse;
import com.artisan.cafe.dto.response.PurchaseUnitResponse;
import com.artisan.cafe.dto.response.StockDocumentLineResponse;
import com.artisan.cafe.dto.response.StockDocumentResponse;
import com.artisan.cafe.dto.response.StockDocumentSummaryResponse;
import com.artisan.cafe.dto.response.StockMovementResponse;
import com.artisan.cafe.dto.response.SupplierDebtResponse;
import com.artisan.cafe.dto.response.SupplierResponse;
import com.artisan.cafe.dto.response.WasteReportResponse;
import com.artisan.cafe.model.PurchaseUnit;
import com.artisan.cafe.model.StockDocument;
import com.artisan.cafe.model.StockDocumentLine;
import com.artisan.cafe.model.Supplier;
import com.artisan.cafe.repository.InventoryReader.IngredientStatusRow;
import com.artisan.cafe.repository.InventoryReader.MovementRow;
import com.artisan.cafe.repository.InventoryReader.StockDocSummaryRow;
import com.artisan.cafe.repository.InventoryReader.SuggestionRow;
import com.artisan.cafe.repository.InventoryReader.SupplierDebtRow;
import com.artisan.cafe.repository.InventoryReader.WasteReportRow;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface InventoryMapper {

    @Mapping(target = "purchaseUnits", ignore = true)
    IngredientResponse toIngredient(IngredientStatusRow row);

    PurchaseUnitResponse toPurchaseUnit(PurchaseUnit unit);

    List<PurchaseUnitResponse> toPurchaseUnits(List<PurchaseUnit> units);

    StockMovementResponse toMovement(MovementRow row);

    List<StockMovementResponse> toMovements(List<MovementRow> rows);

    IngredientSuggestionResponse toSuggestion(SuggestionRow row);

    List<IngredientSuggestionResponse> toSuggestions(List<SuggestionRow> rows);

    StockDocumentSummaryResponse toDocSummary(StockDocSummaryRow row);

    List<StockDocumentSummaryResponse> toDocSummaries(List<StockDocSummaryRow> rows);

    @Mapping(target = "supplierName", ignore = true)
    @Mapping(target = "lines", ignore = true)
    @Mapping(target = "actualLossPercent", ignore = true)
    @Mapping(target = "lossLimitPercent", ignore = true)
    @Mapping(target = "overLossLimit", ignore = true)
    StockDocumentResponse toDocResponse(StockDocument doc);

    @Mapping(target = "ingredientCode", ignore = true)
    @Mapping(target = "ingredientName", ignore = true)
    @Mapping(target = "unit", ignore = true)
    @Mapping(target = "purchaseUnitName", ignore = true)
    @Mapping(target = "purchaseFactor", ignore = true)
    StockDocumentLineResponse toLineResponse(StockDocumentLine line);

    SupplierResponse toSupplier(Supplier supplier);

    List<SupplierResponse> toSuppliers(List<Supplier> suppliers);

    SupplierDebtResponse toSupplierDebt(SupplierDebtRow row);

    List<SupplierDebtResponse> toSupplierDebts(List<SupplierDebtRow> rows);

    WasteReportResponse toWasteReport(WasteReportRow row);

    List<WasteReportResponse> toWasteReports(List<WasteReportRow> rows);
}
