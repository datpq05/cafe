package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UnderstaffedWarningResponse {

    private LocalDate workDate;
    private Long templateId;
    private String templateCode;
    private String templateName;
    private String position;
    private int required;
    private int actual;
}
