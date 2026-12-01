package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.StockDocumentKind;
import com.artisan.cafe.common.enums.StockDocumentStatus;
import com.artisan.cafe.dto.request.PostStockDocumentRequest;
import com.artisan.cafe.dto.request.StockDocumentRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.StockDocumentResponse;
import com.artisan.cafe.dto.response.StockDocumentSummaryResponse;
import com.artisan.cafe.dto.response.WasteReportResponse;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

public interface StockDocumentService {

    void requireCreateAccess();

    void requireManage();

    PageResponse<StockDocumentSummaryResponse> list(StockDocumentKind kind, StockDocumentStatus status,
                                                    LocalDate from, LocalDate to, int page, int size);

    StockDocumentResponse get(long id);

    StockDocumentResponse create(StockDocumentRequest request);

    StockDocumentResponse update(long id, StockDocumentRequest request);

    StockDocumentResponse submit(long id);

    StockDocumentResponse post(long id, PostStockDocumentRequest request);

    StockDocumentResponse cancel(long id);

    List<WasteReportResponse> wasteReport(YearMonth month);
}
