package com.artisan.cafe;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Kết nối thật qua Tomcat: X-Forwarded-For chỉ được tin khi đến từ proxy nằm trong danh sách tin cậy. */
abstract class ForwardedHeadersBase extends OrderTestBase {

    @LocalServerPort
    int port;

    String actorOfForwardedOrder(String forwardedFor) throws Exception {
        UUID key = UUID.randomUUID();
        var payload = takeaway(line(latteS, 1));
        payload.put("guestPhone", "0900000004");
        String body = json.writeValueAsString(payload);
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/public/orders"))
                .header("Content-Type", "application/json").header("Idempotency-Key", key.toString())
                .header("X-Forwarded-For", forwardedFor).POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(201);
        return owner.sql("SELECT actor FROM request_keys WHERE key = ?").param(key).query(String.class).single();
    }
}

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "server.tomcat.remoteip.internal-proxies=10\\.99\\.99\\.99")
class UntrustedProxyTests extends ForwardedHeadersBase {

    @Test
    void forwardedForFromUntrustedClientIsIgnored() throws Exception {
        assertThat(actorOfForwardedOrder("203.0.113.7")).isEqualTo("GUEST:127.0.0.1");
    }
}

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TrustedLoopbackProxyTests extends ForwardedHeadersBase {

    @Test
    void forwardedForFromLoopbackProxyIsUsedAndDefaultTrustsLoopbackOnly() throws Exception {
        assertThat(actorOfForwardedOrder("203.0.113.8")).isEqualTo("GUEST:203.0.113.8");
    }
}
