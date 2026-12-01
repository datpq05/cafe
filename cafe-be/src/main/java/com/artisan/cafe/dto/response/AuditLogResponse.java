package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Data;

@Data
public class AuditLogResponse {

    private long id;
    private Long employeeId;
    private String employeeName;
    private String action;
    private String module;
    private String recordId;
    private Object oldValue;
    private Object newValue;
    private String ip;
    private String device;
    private OffsetDateTime createdAt;
}
