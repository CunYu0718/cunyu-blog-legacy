package com.example.blog.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

class ClientAddressResolverTest {
    private final ClientAddressResolver resolver = new ClientAddressResolver();

    @Test
    void trustsRealIpOnlyFromLoopbackProxy() {
        HttpServletRequest proxied = mock(HttpServletRequest.class);
        when(proxied.getRemoteAddr()).thenReturn("127.0.0.1");
        when(proxied.getHeader("X-Real-IP")).thenReturn("203.0.113.9");
        assertThat(resolver.resolve(proxied)).isEqualTo("203.0.113.9");

        HttpServletRequest direct = mock(HttpServletRequest.class);
        when(direct.getRemoteAddr()).thenReturn("198.51.100.2");
        when(direct.getHeader("X-Real-IP")).thenReturn("203.0.113.9");
        assertThat(resolver.resolve(direct)).isEqualTo("198.51.100.2");
    }
}
