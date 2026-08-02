package com.example.blog.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.common.ApiException;
import com.example.blog.user.UserAccount;
import com.example.blog.user.UserRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AccountRecoveryServiceTest {
    @Mock private AccountActionTokenRepository actionTokenRepository;
    @Mock private AuthTokenRepository authTokenRepository;
    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AccountMailService mailService;

    private AccountRecoveryService service;

    @BeforeEach
    void setUp() {
        service = new AccountRecoveryService(
                actionTokenRepository,
                authTokenRepository,
                userRepository,
                passwordEncoder,
                new SecureTokenCodec(),
                mailService
        );
    }

    @Test
    void unknownEmailKeepsPasswordResetResponsePrivate() {
        when(mailService.isEnabled()).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        service.requestPasswordReset("missing@example.com");

        verify(mailService, never()).sendPasswordReset(anyString(), anyString());
        verify(actionTokenRepository, never()).save(any());
    }

    @Test
    void validEmailVerificationMarksTheAccountVerified() {
        UserAccount user = new UserAccount();
        AccountActionToken token = token(user, LocalDateTime.now().plusMinutes(5));
        when(actionTokenRepository.findActiveForUpdate(anyString(), eq(AccountActionType.EMAIL_VERIFICATION)))
                .thenReturn(Optional.of(token));

        service.verifyEmail("raw-token");

        assertThat(user.getEmailVerifiedAt()).isNotNull();
    }

    @Test
    void resendVerificationIssuesANewPrivateTokenForKnownUnverifiedEmail() {
        UserAccount user = new UserAccount();
        user.setEmail("reader@example.com");
        user.setEnabled(true);
        when(mailService.isEnabled()).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.of(user));

        service.requestVerification(" Reader@example.com ");

        verify(actionTokenRepository).deleteByUserIdAndType(user.getId(), AccountActionType.EMAIL_VERIFICATION);
        verify(actionTokenRepository).save(any(AccountActionToken.class));
        verify(mailService).sendVerification(eq("reader@example.com"), anyString());
    }

    @Test
    void expiredTokenCannotBeUsed() {
        AccountActionToken token = token(new UserAccount(), LocalDateTime.now().minusSeconds(1));
        when(actionTokenRepository.findActiveForUpdate(anyString(), eq(AccountActionType.EMAIL_VERIFICATION)))
                .thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.verifyEmail("expired-token"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("过期");
    }

    @Test
    void passwordResetChangesPasswordAndRevokesSessions() {
        UserAccount user = org.mockito.Mockito.mock(UserAccount.class);
        when(user.getId()).thenReturn(17L);
        AccountActionToken token = token(user, LocalDateTime.now().plusMinutes(5));
        when(actionTokenRepository.findActiveForUpdate(anyString(), eq(AccountActionType.PASSWORD_RESET)))
                .thenReturn(Optional.of(token));
        when(passwordEncoder.encode("new-password-2026")).thenReturn("encoded-password");

        service.resetPassword("raw-token", "new-password-2026");

        verify(user).setPasswordHash("encoded-password");
        verify(user).setEmailVerifiedAt(any(LocalDateTime.class));
        verify(authTokenRepository).revokeActiveTokensForUser(eq(17L), any(LocalDateTime.class));
    }

    private AccountActionToken token(UserAccount user, LocalDateTime expiresAt) {
        AccountActionToken token = new AccountActionToken();
        token.setUser(user);
        token.setType(AccountActionType.EMAIL_VERIFICATION);
        token.setTokenHash("hash");
        token.setExpiresAt(expiresAt);
        return token;
    }
}
