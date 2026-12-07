package com.shringara.interiors.service;

import org.springframework.stereotype.Component;
import java.time.Clock;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/** Simple per-process fixed-window limiter for the public chatbot endpoint. */
@Component
public class AssistantRateLimiter {
    private static final int MAX_REQUESTS = 10;
    private static final long WINDOW_MILLIS = 60_000;
    private static final int MAX_TRACKED_CLIENTS = 10_000;
    private final Clock clock;
    private final Map<String, Window> clients = new LinkedHashMap<>();

    public AssistantRateLimiter() { this(Clock.systemUTC()); }
    AssistantRateLimiter(Clock clock) { this.clock = clock; }

    public synchronized boolean allow(String clientKey) {
        long now = clock.millis();
        Iterator<Map.Entry<String, Window>> iterator = clients.entrySet().iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().getValue().startedAt >= WINDOW_MILLIS) iterator.remove();
        }
        Window window = clients.get(clientKey);
        if (window == null) {
            if (clients.size() >= MAX_TRACKED_CLIENTS) clients.remove(clients.keySet().iterator().next());
            clients.put(clientKey, new Window(now, 1));
            return true;
        }
        if (window.requests >= MAX_REQUESTS) return false;
        window.requests++;
        return true;
    }

    private static final class Window {
        private final long startedAt;
        private int requests;
        private Window(long startedAt, int requests) { this.startedAt = startedAt; this.requests = requests; }
    }
}
