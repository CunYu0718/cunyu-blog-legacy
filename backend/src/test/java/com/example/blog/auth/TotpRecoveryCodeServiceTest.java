package com.example.blog.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.user.UserAccount;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TotpRecoveryCodeServiceTest {
    @Test
    void createsEightOneTimeRecoveryCodes() {
        TotpRecoveryCodeRepository repository = org.mockito.Mockito.mock(TotpRecoveryCodeRepository.class);
        SecureTokenCodec codec = new SecureTokenCodec();
        TotpRecoveryCodeService service = new TotpRecoveryCodeService(repository, codec);
        UserAccount user = org.mockito.Mockito.mock(UserAccount.class);
        when(user.getId()).thenReturn(9L);

        List<String> codes = service.replaceCodes(user);

        assertThat(codes).hasSize(8).allMatch(code -> code.matches("[A-F0-9]{5}-[A-F0-9]{5}"));
        verify(repository).deleteByUserId(9L);
        verify(repository).saveAll(anyList());
    }

    @Test
    void consumesAValidUnusedRecoveryCode() {
        TotpRecoveryCodeRepository repository = org.mockito.Mockito.mock(TotpRecoveryCodeRepository.class);
        SecureTokenCodec codec = new SecureTokenCodec();
        TotpRecoveryCodeService service = new TotpRecoveryCodeService(repository, codec);
        TotpRecoveryCode entity = new TotpRecoveryCode();
        String hash = codec.hash(codec.normalizeRecoveryCode("ABCDE-12345"));
        when(repository.findUnusedForUpdate(4L, hash)).thenReturn(Optional.of(entity));

        assertThat(service.consume(4L, "abcde-12345")).isTrue();
    }
}
