package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.OptionGroupKind;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OptionGroupResponse {

    private long id;
    private String name;
    private OptionGroupKind kind;
    private int minSelect;
    private int maxSelect;
}
