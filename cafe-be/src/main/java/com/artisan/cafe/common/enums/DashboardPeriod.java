package com.artisan.cafe.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DashboardPeriod {
    TODAY(1), WEEK(7), MONTH(30);

    private final int days;
}
