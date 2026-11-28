package io.github.javieroterosobrino.dispatcherlab.api.config;

import io.github.javieroterosobrino.dispatcherlab.core.i18n.Messages;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cheap abuse protection for a public demo API, applied before any parsing work:
 * <ul>
 *   <li>rejects bodies larger than {@code dispatcher-lab.max-body-bytes} (413);</li>
 *   <li>fixed-window rate limit per client IP (429 with {@code Retry-After}).</li>
 * </ul>
 * State is in memory, which is fine for a single small instance; it resets on restart.
 */
@Component
public class ApiGuardFilter extends OncePerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000;
    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private final DispatcherLabProperties properties;
    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Autowired
    public ApiGuardFilter(DispatcherLabProperties properties) {
        this(properties, Clock.systemUTC());
    }

    ApiGuardFilter(DispatcherLabProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || "OPTIONS".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > properties.maxBodyBytes()) {
            reject(response, HttpStatus.CONTENT_TOO_LARGE, Messages.get(Messages.supported(request.getLocale()), "api.tooLarge", properties.maxBodyBytes()));
            return;
        }

        long now = clock.millis();
        if (windows.size() > MAX_TRACKED_CLIENTS) {
            windows.values().removeIf(w -> now - w.start >= WINDOW_MILLIS);
        }
        Window window = windows.compute(clientIp(request), (ip, w) ->
                w == null || now - w.start >= WINDOW_MILLIS ? new Window(now) : w.increment());
        if (window.count > properties.requestsPerMinute()) {
            long retryAfter = Math.max(1, (window.start + WINDOW_MILLIS - now) / 1000);
            response.setHeader("Retry-After", Long.toString(retryAfter));
            reject(response, HttpStatus.TOO_MANY_REQUESTS, Messages.get(Messages.supported(request.getLocale()), "api.rateLimited", retryAfter));
            return;
        }
        chain.doFilter(request, response);
    }

    private String clientIp(HttpServletRequest request) {
        if (properties.trustForwardedFor()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                // The proxy appends the address it saw; earlier entries are client-controlled and spoofable.
                String[] hops = forwarded.split(",");
                return hops[hops.length - 1].strip();
            }
        }
        return request.getRemoteAddr();
    }

    private static void reject(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"status\":" + status.value() + ",\"title\":\"" + status.getReasonPhrase()
                + "\",\"detail\":\"" + detail.replace("\"", "'") + "\"}");
    }

    private static final class Window {
        final long start;
        int count = 1;

        Window(long start) {
            this.start = start;
        }

        Window increment() {
            count++;
            return this;
        }
    }
}
