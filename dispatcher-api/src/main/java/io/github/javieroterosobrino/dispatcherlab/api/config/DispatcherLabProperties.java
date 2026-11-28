package io.github.javieroterosobrino.dispatcherlab.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * @param allowedOrigins     browser origins allowed to call the API (CORS)
 * @param requestsPerMinute  per-client request budget for {@code /api/**}
 * @param maxBodyBytes       largest accepted request body
 * @param trustForwardedFor  use the last {@code X-Forwarded-For} address (added by the proxy) as client IP; true behind Cloud Run
 */
@ConfigurationProperties("dispatcher-lab")
public record DispatcherLabProperties(
        @DefaultValue("http://localhost:4321") List<String> allowedOrigins,
        @DefaultValue("60") int requestsPerMinute,
        @DefaultValue("131072") long maxBodyBytes,
        @DefaultValue("false") boolean trustForwardedFor) {
}
