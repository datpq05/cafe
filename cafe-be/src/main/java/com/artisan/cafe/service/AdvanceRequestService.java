package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.AdvanceRequestStatus;
import com.artisan.cafe.dto.request.ApproveAdvanceRequest;
import com.artisan.cafe.dto.request.RejectAdvanceRequest;
import com.artisan.cafe.dto.request.SubmitAdvanceRequest;
import com.artisan.cafe.dto.response.AdvanceRequestResponse;
import com.artisan.cafe.dto.response.PageResponse;

public interface AdvanceRequestService {

    AdvanceRequestResponse submit(SubmitAdvanceRequest request);

    PageResponse<AdvanceRequestResponse> listMine(int page, int size);

    PageResponse<AdvanceRequestResponse> list(AdvanceRequestStatus status, int page, int size);

    void requireDecisionAccess();

    AdvanceRequestResponse approve(long id, ApproveAdvanceRequest request);

    AdvanceRequestResponse reject(long id, RejectAdvanceRequest request);
}
