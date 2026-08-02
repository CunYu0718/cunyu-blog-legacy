package com.example.blog.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class TotpServiceTest {
    private final TotpService service = new TotpService();

    @Test
    void verifiesKnownRfcVectorWithSixDigits() {
        String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
        assertThat(service.verifyAt(secret, "287082", Instant.ofEpochSecond(59))).isTrue();
        assertThat(service.verifyAt(secret, "000000", Instant.ofEpochSecond(59))).isFalse();
    }

    @Test
    void createsProvisioningUriWithoutLeakingWhitespace() {
        String secret = service.generateSecret();
        assertThat(secret).matches("[A-Z2-7]{32}");
        assertThat(service.provisioningUri("admin", secret))
                .startsWith("otpauth://totp/")
                .contains("secret=" + secret)
                .doesNotContain(" ");
    }
}
