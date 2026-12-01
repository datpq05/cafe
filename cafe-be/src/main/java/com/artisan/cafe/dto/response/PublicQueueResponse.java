package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Chỉ số gọi, không có tên hay số điện thoại khách. */
@Getter
@AllArgsConstructor
public class PublicQueueResponse {

    private final List<Integer> serving;
    private final List<Integer> preparing;
}
