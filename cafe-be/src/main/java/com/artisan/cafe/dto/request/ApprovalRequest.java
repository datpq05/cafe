package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ApprovalRequest {

    @NotBlank(message = "Nhập mã nhân viên")
    @Size(max = 100, message = "Mã nhân viên quá dài")
    @Pattern(regexp = "[^\\x00]*", message = "Mã nhân viên không hợp lệ")
    private String employeeCode;

    @NotBlank(message = "Nhập PIN")
    @Size(max = 72, message = "PIN quá dài")
    private String pin;

    @NotBlank(message = "Nhập quyền cần duyệt")
    @Size(max = 100, message = "Mã quyền quá dài")
    @Pattern(regexp = "[^\\x00]*", message = "Mã quyền không hợp lệ")
    private String permission;

    @NotBlank(message = "Nhập thao tác cần duyệt")
    @Size(max = 500, message = "Thao tác cần duyệt quá dài")
    @Pattern(regexp = "[^\\x00]*", message = "Thao tác cần duyệt không hợp lệ")
    private String target;
}
