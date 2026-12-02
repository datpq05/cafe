package com.artisan.cafe.configuration;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/** /topic/public/** công khai; /topic/staff/** chỉ nhân viên; /topic/customer/{id}/** chỉ đúng khách đó. */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final Pattern CUSTOMER_TOPIC = Pattern.compile("^/topic/customer/(\\d+)(?:/[\\w-]+)?$");

    private final AppProperties props;
    private final JwtDecoder jwtDecoder;
    private final StaffJwtConverter converter;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins(props.getCors().getAllowedOrigins().toArray(String[]::new));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                authorize(MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class));
                return message;
            }
        });
    }

    public void authorize(StompHeaderAccessor stomp) {
        if (stomp == null || stomp.getCommand() == null) {
            return;
        }
        if (stomp.getCommand() == StompCommand.CONNECT || stomp.getCommand() == StompCommand.STOMP) {
            String header = stomp.getFirstNativeHeader("Authorization");
            if (header != null && header.startsWith("Bearer ")) {
                try {
                    stomp.setUser(converter.convert(jwtDecoder.decode(header.substring(7))));
                } catch (org.springframework.security.oauth2.jwt.JwtException e) {
                    // Mọi token không hợp lệ (chữ ký, hết hạn, phiên đã bị thu hồi khi đổi mật khẩu…) trả cùng một lỗi
                    throw new org.springframework.security.oauth2.server.resource.InvalidBearerTokenException(
                            "Token không hợp lệ", e);
                }
            }
        } else if (stomp.getCommand() == StompCommand.SUBSCRIBE) {
            String to = String.valueOf(stomp.getDestination());
            boolean allowed = to.matches("/topic/public/[\\w/-]+")
                    || (to.matches("/topic/staff/[\\w/-]+") && stomp.getUser() instanceof StaffAuthentication)
                    || isAllowedCustomerTopic(to, stomp.getUser());
            if (!allowed) {
                throw new AccessDeniedException("Không được nghe kênh này");
            }
        } else if (stomp.getCommand() == StompCommand.SEND) {
            throw new AccessDeniedException("Máy khách không được gửi");
        }
    }

    private static boolean isAllowedCustomerTopic(String destination, Object principal) {
        if (!(principal instanceof CustomerAuthentication customer)) {
            return false;
        }
        Matcher m = CUSTOMER_TOPIC.matcher(destination);
        return m.matches() && Long.toString(customer.getCustomerId()).equals(m.group(1));
    }
}
