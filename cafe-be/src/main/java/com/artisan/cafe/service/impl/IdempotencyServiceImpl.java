package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.model.RequestKey;
import com.artisan.cafe.repository.RequestKeyRepository;
import com.artisan.cafe.service.IdempotencyService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

@Service
public class IdempotencyServiceImpl implements IdempotencyService {

    private static final Set<Integer> CACHEABLE_ERRORS = Set.of(400, 404, 409, 422);

    private final RequestKeyRepository keys;
    private final JsonMapper json;
    private final ObjectReader bodyReader;
    private final ObjectWriter sortedJson;

    public IdempotencyServiceImpl(RequestKeyRepository keys, JsonMapper json) {
        this.keys = keys;
        this.json = json;
        this.bodyReader = json.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.sortedJson = json.writer().with(JsonNodeFeature.WRITE_PROPERTIES_SORTED);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Throwable.class)
    public ResponseEntity<?> execute(IdempotencyRequest request, Runnable authorize, Operation operation) throws Throwable {
        authorize.run();
        String hash = fingerprint(request.getBody(), request.getQuery());
        var key = request.getKey();
        String actor = request.getActor();
        String endpoint = request.getEndpoint();
        var existing = keys.find(key, actor, endpoint);
        if (existing.isPresent()) {
            return replay(existing.get(), hash);
        }
        // Khi một giao dịch khác đang giữ khóa, INSERT chờ; SELECT sau đó thấy kết quả đã commit.
        boolean claimed = keys.claim(key, actor, endpoint, hash);
        authorize.run();
        if (!claimed) {
            return replay(keys.find(key, actor, endpoint).orElseThrow(), hash);
        }

        ResponseEntity<?> result = operation.run();
        int status = result.getStatusCode().value();
        if (!result.getStatusCode().is2xxSuccessful() && !CACHEABLE_ERRORS.contains(status)) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return result;
        }
        String response = result.getBody() == null ? null : json.writeValueAsString(result.getBody());
        keys.complete(key, actor, endpoint, status, response);
        return result;
    }

    private ResponseEntity<?> replay(RequestKey existing, String hash) {
        if (!hash.equals(existing.getBodyHash())) {
            throw new AppException(ErrorCode.IDEMPOTENCY_MISMATCH, "Idempotency-Key đã dùng với nội dung khác");
        }
        String response = existing.getResponse();
        return ResponseEntity.status(existing.getStatus()).body(response == null ? null : json.readTree(response));
    }

    private String fingerprint(byte[] body, String query) {
        byte[] canonical = body;
        if (body.length > 0) {
            try {
                JsonNode tree = bodyReader.readTree(body);
                canonical = sortedJson.writeValueAsBytes(tree);
            } catch (JacksonException e) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Không đọc được dữ liệu gửi lên");
            }
        }
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            hash.update(canonical);
            hash.update((byte) 0);
            return HexFormat.of().formatHex(hash.digest(Objects.toString(query, "").getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không khả dụng", e);
        }
    }
}
