package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.SupplierPaymentRequest;
import com.artisan.cafe.dto.request.SupplierRequest;
import com.artisan.cafe.dto.response.SupplierDebtResponse;
import com.artisan.cafe.dto.response.SupplierPaymentResponse;
import com.artisan.cafe.dto.response.SupplierResponse;
import java.util.List;

public interface SupplierService {

    void requireManage();

    List<SupplierResponse> list();

    SupplierResponse create(SupplierRequest request);

    SupplierResponse update(long id, SupplierRequest request);

    List<SupplierDebtResponse> debts();

    SupplierPaymentResponse pay(long supplierId, SupplierPaymentRequest request);
}
