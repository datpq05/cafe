package com.artisan.cafe.common.enums;

public enum PaymentProvider {
    VNPAY("VNPAY"),
    MOMO("MoMo");

    private final String displayName;

    PaymentProvider(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
