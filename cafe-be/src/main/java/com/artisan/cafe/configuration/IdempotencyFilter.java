package com.artisan.cafe.configuration;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.exception.AppException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.UriUtils;

@Configuration(proxyBeanMethods = false)
public class IdempotencyFilter extends OncePerRequestFilter implements WebMvcConfigurer {

    private static final int MAX_JSON_BYTES = 2 * 1024 * 1024;
    private static final Set<String> MUTATIONS = Set.of("POST", "PUT", "PATCH", "DELETE");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !MUTATIONS.contains(request.getMethod()) || request.getHeader(IdempotencyRequest.HEADER) == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(new BufferedRequest(request), response);
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.getParameterType() == IdempotencyRequest.class;
            }

            @Override
            public IdempotencyRequest resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
                                                      NativeWebRequest webRequest, WebDataBinderFactory binder)
                    throws IOException {
                HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
                UUID key = parseKey(request);
                BufferedRequest buffered = webRequest.getNativeRequest(BufferedRequest.class);
                if (buffered == null) {
                    throw new IllegalStateException("IdempotencyRequest chỉ dùng cho endpoint ghi đồng bộ");
                }
                String actor = CurrentUser.employeeId().map(id -> "STAFF:" + id)
                        .or(() -> CurrentUser.customerId().map(id -> "CUSTOMER:" + id))
                        .orElseGet(() -> "GUEST:" + request.getRemoteAddr());
                String path = UriUtils.decode(ServletRequestPathUtils.getCachedPathValue(request), StandardCharsets.UTF_8);
                return new IdempotencyRequest(key, actor, request.getMethod() + " " + path, buffered.body(),
                        request.getQueryString());
            }
        });
    }

    private static UUID parseKey(HttpServletRequest request) {
        var values = Collections.list(request.getHeaders(IdempotencyRequest.HEADER));
        if (values.size() == 1) {
            String value = values.getFirst();
            try {
                UUID key = UUID.fromString(value);
                if (key.toString().equalsIgnoreCase(value)) {
                    return key;
                }
            } catch (IllegalArgumentException ignored) {
                // UUID.fromString cũng chấp nhận một số dạng rút gọn; chỉ nhận dạng chuẩn.
            }
        }
        throw new AppException(ErrorCode.INVALID_INPUT, "Idempotency-Key phải là một UUID hợp lệ");
    }

    private static final class BufferedRequest extends HttpServletRequestWrapper {

        private byte[] body;
        private ServletInputStream input;

        BufferedRequest(HttpServletRequest request) {
            super(request);
        }

        byte[] body() throws IOException {
            if (body == null) {
                if (getContentLengthLong() > MAX_JSON_BYTES) {
                    throw tooLarge();
                }
                body = super.getInputStream().readNBytes(MAX_JSON_BYTES + 1);
            }
            if (body.length > MAX_JSON_BYTES) {
                throw tooLarge();
            }
            return body;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (input == null) {
                var bytes = new ByteArrayInputStream(body());
                input = new ServletInputStream() {
                    @Override
                    public int read() {
                        return bytes.read();
                    }

                    @Override
                    public int read(byte[] buffer, int offset, int length) {
                        return bytes.read(buffer, offset, length);
                    }

                    @Override
                    public boolean isFinished() {
                        return bytes.available() == 0;
                    }

                    @Override
                    public boolean isReady() {
                        return true;
                    }

                    @Override
                    public void setReadListener(ReadListener listener) {
                        throw new UnsupportedOperationException("IdempotencyRequest chỉ dùng cho endpoint đồng bộ");
                    }
                };
            }
            return input;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            String encoding = getCharacterEncoding();
            Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }

        private AppException tooLarge() {
            return new AppException(ErrorCode.PAYLOAD_TOO_LARGE, "Nội dung yêu cầu vượt quá 2 MiB");
        }
    }
}
