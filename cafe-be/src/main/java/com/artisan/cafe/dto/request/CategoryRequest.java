package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CategoryRequest {

    @NotBlank(message = "Tên danh mục không được trống")
    @Size(max = 200, message = "Tên danh mục quá dài")
    private String name;
    private String description;
    private String imageUrl;
    private int displayOrder;
    private Boolean active = Boolean.TRUE;
}
