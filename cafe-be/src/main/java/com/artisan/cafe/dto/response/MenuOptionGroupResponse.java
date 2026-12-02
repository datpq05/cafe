package com.artisan.cafe.dto.response;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MenuOptionGroupResponse extends OptionGroupResponse {

    private List<OptionValueResponse> values = new ArrayList<>();

    public boolean isRequired() {
        return getMinSelect() > 0;
    }
}
