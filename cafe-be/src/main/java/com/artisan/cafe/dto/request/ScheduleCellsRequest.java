package com.artisan.cafe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ScheduleCellsRequest {

    @NotNull
    @Valid
    private List<ScheduleCellRequest> cells;
}
