package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OptionValueResponse {

    private long id;
    private long groupId;
    private String name;
    private long price;
    private boolean isDefault;
    private boolean available;
    private int displayOrder;
}
