package com.artisan.cafe.configuration;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Giới hạn số đơn khách ẩn danh theo IP, lưu trong bộ nhớ nên chỉ đúng cho một máy chủ. */
@Component
public class PublicOrderRateLimiter {

    private static final int MAX_ORDERS = 10;
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private static final int MAX_IPS = 10_000;

    private final Clock clock;
    private final int maxOrders;
    private final Duration window;
    private final int maxIps;
    private final Map<String, Deque<Long>> hits = new LinkedHashMap<>(16, 0.75f, true);

    @Autowired
    public PublicOrderRateLimiter() {
        this(Clock.systemUTC(), MAX_ORDERS, WINDOW, MAX_IPS);
    }

    public PublicOrderRateLimiter(Clock clock, int maxOrders, Duration window, int maxIps) {
        this.clock = clock;
        this.maxOrders = maxOrders;
        this.window = window;
        this.maxIps = maxIps;
    }

    /** Ghi một lượt đặt; false nếu IP đã đủ hạn mức trong cửa sổ thời gian. */
    public synchronized boolean tryAcquire(String ip) {
        long now = clock.millis();
        long since = now - window.toMillis();
        Deque<Long> own = hits.get(ip);
        if (own != null) {
            trim(own, since);
        } else {
            makeRoom(since);
            own = new ArrayDeque<>();
            hits.put(ip, own);
        }
        if (own.size() >= maxOrders) {
            return false;
        }
        own.addLast(now);
        return true;
    }

    private void makeRoom(long since) {
        if (hits.size() < maxIps) {
            return;
        }
        for (Iterator<Deque<Long>> it = hits.values().iterator(); it.hasNext();) {
            Deque<Long> times = it.next();
            trim(times, since);
            if (times.isEmpty()) {
                it.remove();
            }
        }
        if (hits.size() >= maxIps) {
            Iterator<String> eldest = hits.keySet().iterator();
            eldest.next();
            eldest.remove();
        }
    }

    private static void trim(Deque<Long> times, long since) {
        while (!times.isEmpty() && times.peekFirst() <= since) {
            times.removeFirst();
        }
    }
}
