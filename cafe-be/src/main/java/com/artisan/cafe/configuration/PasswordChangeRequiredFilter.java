package com.artisan.cafe.configuration;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.dto.response.ApiError;
import com.artisan.cafe.repository.PermissionReader;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/** Chặn mọi API nghiệp vụ nếu nhân viên chưa đổi mật khẩu tạm ở lần đăng nhập đầu. */
@RequiredArgsConstructor
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    private final PermissionReader permissions;
    private final JsonMapper json;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            return true;
        }
        String method = request.getMethod();
        return ("PUT".equals(method) && "/api/me/password".equals(path))
                || ("GET".equals(method) && "/api/auth/me".equals(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof StaffAuthentication staff
                && permissions.mustChangePassword(staff.getEmployeeId())) {
            response.setStatus(ErrorCode.PASSWORD_CHANGE_REQUIRED.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(json.writeValueAsString(
                    ApiError.of(ErrorCode.PASSWORD_CHANGE_REQUIRED.name(), "Bạn phải đổi mật khẩu trước khi tiếp tục")));
            return;
        }
        chain.doFilter(request, response);
    }
}
