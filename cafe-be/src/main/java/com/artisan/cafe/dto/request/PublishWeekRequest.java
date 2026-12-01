package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PublishWeekRequest {

    @NotNull
    private LocalDate week;
}
