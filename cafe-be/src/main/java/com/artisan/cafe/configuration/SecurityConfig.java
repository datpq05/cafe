package com.artisan.cafe.configuration;

import com.artisan.cafe.exception.JsonSecurityErrors;
import com.artisan.cafe.repository.PermissionReader;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, StaffJwtConverter converter, JsonSecurityErrors errors,
                          PermissionReader permissions, JsonMapper json) throws Exception {
        return http
                .csrf(csrf -> csrf.disable()) // API không dùng cookie
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/auth/login",
                                "/api/customer/auth/otp", "/api/customer/auth/otp/verify",
                                "/api/customer/auth/login", "/api/customer/auth/password/reset",
                                "/api/customer/auth/register", "/api/customer/auth/register/verify",
                                "/api/customer/auth/activate", "/api/customer/auth/activate-link").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/menu/**", "/api/media/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/public/tables/*", "/api/public/orders/*",
                                "/api/public/queue", "/api/public/payment-gateways",
                                "/api/public/vnpay/ipn", "/api/public/vnpay/return",
                                "/api/public/momo/return").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/public/quote", "/api/public/orders", "/api/public/orders/*/items",
                                "/api/public/orders/*/vnpay", "/api/public/orders/*/momo",
                                "/api/public/momo/ipn",
                                "/api/public/orders/*/promotion", "/api/public/orders/*/points",
                                "/api/public/orders/*/voucher")
                        .permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/public/orders/*/promotion").permitAll()
                        .requestMatchers("/api/customer/**").access((authentication, context) ->
                                new AuthorizationDecision(authentication.get() instanceof CustomerAuthentication))
                        .requestMatchers("/ws", "/swagger", "/swagger-ui/**", "/v3/api-docs/**", "/error").permitAll()
                        // Chặn quyền trước khi đọc và kiểm dữ liệu gửi lên; service vẫn kiểm lại.
                        .requestMatchers(HttpMethod.GET, "/api/pos/cash-shifts/current").hasAuthority("CASH_SHIFT")
                        .requestMatchers(HttpMethod.POST, "/api/pos/cash-shifts", "/api/pos/cash-shifts/*/close")
                        .hasAuthority("CASH_SHIFT")
                        .requestMatchers(HttpMethod.POST, "/api/pos/cash-shifts/*/approve").hasAuthority("CASH_APPROVE")
                        .requestMatchers(HttpMethod.POST, "/api/pos/orders/*/payments", "/api/pos/orders/*/vnpay",
                                "/api/pos/orders/*/momo",
                                "/api/pos/payments/*/cancel", "/api/pos/payments/*/refunds",
                                "/api/pos/orders/*/discounts/manual")
                        .hasAuthority("ORDER_PAYMENT")
                        .requestMatchers(HttpMethod.DELETE, "/api/pos/orders/*/discounts/manual")
                        .hasAuthority("ORDER_PAYMENT")
                        .requestMatchers(HttpMethod.GET, "/api/pos/orders/*/invoice", "/api/pos/invoices")
                        .hasAuthority("ORDER_PAYMENT")
                        .requestMatchers(HttpMethod.GET, "/api/admin/payments/review").hasAuthority("REPORT_VIEW")
                        .requestMatchers(HttpMethod.GET, "/api/admin/dashboard")
                        .hasAnyAuthority("SHIFT_MANAGE", "REPORT_VIEW")
                        .requestMatchers(HttpMethod.GET, "/api/admin/orders")
                        .hasAnyAuthority("REPORT_VIEW", "ORDER_CREATE")
                        .requestMatchers(HttpMethod.GET, "/api/admin/reports/**")
                        .hasAuthority("REPORT_VIEW")
                        .requestMatchers(HttpMethod.GET, "/api/admin/cash-shifts")
                        .hasAuthority("CASH_APPROVE")
                        .requestMatchers("/api/admin/cash-transactions", "/api/admin/cash-transactions/**")
                        .hasAuthority("REPORT_VIEW")
                        .requestMatchers(HttpMethod.GET, "/api/admin/funds", "/api/admin/audit-logs",
                                "/api/admin/einvoices")
                        .hasAuthority("REPORT_VIEW")
                        .requestMatchers(HttpMethod.POST, "/api/admin/orders/*/einvoice",
                                "/api/admin/einvoices/*/retry", "/api/admin/einvoices/*/adjust")
                        .hasAuthority("REPORT_VIEW")
                        .requestMatchers(HttpMethod.POST, "/api/pos/orders/*/einvoice")
                        .hasAuthority("ORDER_PAYMENT")
                        .requestMatchers("/api/admin/settings")
                        .hasAuthority("USER_MANAGE")
                        .requestMatchers("/api/admin/employees/*/compensations",
                                "/api/admin/employees/*/advances").hasAuthority("PAYROLL_FINALIZE")
                        .requestMatchers(HttpMethod.GET, "/api/admin/payrolls", "/api/admin/payrolls/*",
                                "/api/admin/payrolls/*/excel")
                        .hasAuthority("PAYROLL_VIEW")
                        .requestMatchers(HttpMethod.POST, "/api/admin/payrolls",
                                "/api/admin/payrolls/*/calculate",
                                "/api/admin/payrolls/*/finalize",
                                "/api/admin/payrolls/*/pay",
                                "/api/admin/payrolls/*/payslips/send")
                        .hasAuthority("PAYROLL_FINALIZE")
                        .requestMatchers("/api/admin/advance-requests", "/api/admin/advance-requests/**")
                        .hasAuthority("PAYROLL_FINALIZE")
                        .requestMatchers(HttpMethod.PATCH, "/api/admin/payslips/*").hasAuthority("PAYROLL_FINALIZE")
                        .requestMatchers("/api/admin/employees", "/api/admin/employees/**",
                                "/api/admin/roles", "/api/admin/roles/**",
                                "/api/admin/permissions")
                        .hasAuthority("USER_MANAGE")
                        .requestMatchers("/api/admin/schedule", "/api/admin/schedule/**",
                                "/api/admin/shift-templates", "/api/admin/shift-templates/**",
                                "/api/admin/swaps", "/api/admin/swaps/**",
                                "/api/admin/leaves", "/api/admin/leaves/**",
                                "/api/admin/attendances", "/api/admin/attendances/**")
                        .hasAuthority("SHIFT_MANAGE")
                        .requestMatchers("/api/admin/categories", "/api/admin/categories/**",
                                "/api/admin/products", "/api/admin/products/**",
                                "/api/admin/option-groups", "/api/admin/option-groups/**",
                                "/api/admin/option-values", "/api/admin/option-values/**",
                                "/api/admin/variants/*/recipe",
                                "/api/admin/promotions", "/api/admin/promotions/**",
                                "/api/admin/media",
                                "/api/admin/customers", "/api/admin/customers/*", "/api/admin/customers/*/points",
                                "/api/admin/rewards", "/api/admin/rewards/**",
                                "/api/admin/tiers", "/api/admin/tiers/**")
                        .hasAuthority("PRODUCT_MANAGE")
                        .requestMatchers(HttpMethod.PUT, "/api/pos/orders/*/customer").hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.GET, "/api/pos/customers", "/api/pos/orders/*/promotions/available")
                        .hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.POST, "/api/pos/customers",
                                "/api/pos/orders/*/promotion", "/api/pos/orders/*/points",
                                "/api/pos/orders/*/voucher")
                        .hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.DELETE, "/api/pos/orders/*/promotion").hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.POST, "/api/admin/stock-documents")
                        .hasAnyAuthority("STOCK_MANAGE", "KITCHEN_UPDATE")
                        .requestMatchers("/api/admin/ingredients", "/api/admin/ingredients/**",
                                "/api/admin/stock-documents", "/api/admin/stock-documents/**",
                                "/api/admin/stock/**",
                                "/api/admin/suppliers", "/api/admin/suppliers/**")
                        .hasAuthority("STOCK_MANAGE")
                        .requestMatchers(HttpMethod.GET, "/api/pos/orders", "/api/pos/orders/*")
                        .hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.POST, "/api/pos/orders", "/api/pos/orders/*/items",
                                "/api/pos/orders/*/confirm", "/api/pos/orders/*/complete")
                        .hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.POST, "/api/pos/orders/*/start", "/api/pos/orders/*/ready",
                                "/api/pos/orders/*/items/*/start")
                        .hasAuthority("KITCHEN_UPDATE")
                        .requestMatchers(HttpMethod.POST, "/api/pos/orders/*/items/*/cancel",
                                "/api/pos/orders/*/cancel", "/api/pos/orders/*/move", "/api/pos/orders/*/split",
                                "/api/pos/orders/*/merge", "/api/pos/tables/*/clean", "/api/pos/reservations")
                        .hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.GET, "/api/pos/tables", "/api/pos/reservations")
                        .hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.PATCH, "/api/pos/reservations/*").hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.GET, "/api/pos/kitchen").hasAuthority("KITCHEN_UPDATE")
                        .requestMatchers(HttpMethod.PATCH, "/api/pos/orders/*/items/*").hasAuthority("ORDER_CREATE")
                        .requestMatchers(HttpMethod.DELETE, "/api/pos/orders/*/items/*").hasAuthority("ORDER_CREATE")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .addFilterAfter(new PasswordChangeRequiredFilter(permissions, json), BearerTokenAuthenticationFilter.class)
                .exceptionHandling(e -> e.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties props) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(props.getCors().getAllowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", IdempotencyRequest.HEADER));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }
}
