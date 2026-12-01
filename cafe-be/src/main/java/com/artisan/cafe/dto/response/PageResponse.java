package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import org.springframework.data.domain.Page;

@Getter
public class PageResponse<T> {

    private final List<T> items;
    private final int page;
    private final int size;
    private final long total;

    public PageResponse(Page<?> page, List<T> items) {
        this(items, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    public PageResponse(List<T> items, int page, int size, long total) {
        this.items = items;
        this.page = page;
        this.size = size;
        this.total = total;
    }
}
