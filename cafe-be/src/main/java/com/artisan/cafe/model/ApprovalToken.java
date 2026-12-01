package com.artisan.cafe.model;

import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Giá trị PostgreSQL trả về khi tạo hoặc dùng mã duyệt. */
@Getter
@AllArgsConstructor
public class ApprovalToken {

    private final UUID id;
    private final long approverId;
}
