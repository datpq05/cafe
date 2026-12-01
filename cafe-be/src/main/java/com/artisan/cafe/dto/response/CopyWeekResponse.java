package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CopyWeekResponse {

    private int copiedCount;
    private List<SkippedShiftResponse> skipped;
}
