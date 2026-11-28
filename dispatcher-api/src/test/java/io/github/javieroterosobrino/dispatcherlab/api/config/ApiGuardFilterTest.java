package io.github.javieroterosobrino.dispatcherlab.api.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class ApiGuardFilterTest {

    private final AtomicLong now = new AtomicLong(1_000_000);
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(now.get());
        }
    };

    private final ApiGuardFilter filter = new ApiGuardFilter(
            new DispatcherLabProperties(List.of(), 2, 1000, true), clock);

    @Test
    void limitsRequestsPerClientWithinWindow() throws Exception {
        assertThat(call("1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(call("1.1.1.1").getStatus()).isEqualTo(200);

        MockHttpServletResponse limited = call("1.1.1.1");
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getHeader("Retry-After")).isEqualTo("60");

        assertThat(call("2.2.2.2").getStatus()).as("other clients are unaffected").isEqualTo(200);

        now.addAndGet(60_000);
        assertThat(call("1.1.1.1").getStatus()).as("new window").isEqualTo(200);
    }

    @Test
    void usesProxyAppendedAddressSoSpoofedHeadersDoNotHelp() throws Exception {
        call("spoofed-1, 9.9.9.9");
        call("spoofed-2, 9.9.9.9");

        assertThat(call("spoofed-3, 9.9.9.9").getStatus()).isEqualTo(429);
    }

    @Test
    void ignoresNonApiPaths() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/swagger-ui.html");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    private MockHttpServletResponse call(String forwardedFor) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/evaluate");
        request.addHeader("X-Forwarded-For", forwardedFor);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
