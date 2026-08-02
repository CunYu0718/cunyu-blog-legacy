package com.example.blog.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import com.example.blog.user.UserAccount;
import com.example.blog.user.UserRepository;
import com.example.blog.user.UserRole;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private AuthTokenRepository tokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private TotpService totpService;
    @Mock private TotpRecoveryCodeService recoveryCodeService;
    @Mock private SecureTokenCodec tokenCodec;
    @Mock private AccountRecoveryService accountRecoveryService;
    @Mock private RegistrationEmailCodeService registrationEmailCodeService;

    @InjectMocks private AuthService authService;

    @Test
    void loginSerializesSessionCreationAndRetainsOnlyTwentyActiveSessions() {
        UserAccount user = new UserAccount();
        ReflectionTestUtils.setField(user, "id", 7L);
        user.setUsername("reader");
        user.setDisplayName("Reader");
        user.setPasswordHash("hash");
        user.setRole(UserRole.USER);
        user.setEnabled(true);
        user.setTotpEnabled(false);
        ReflectionTestUtils.setField(user, "createdAt", LocalDateTime.now());
        ReflectionTestUtils.setField(user, "updatedAt", LocalDateTime.now());
        List<Long> retainedIds = LongStream.rangeClosed(81, 100).boxed().toList();
        when(userRepository.findLockedByUsernameIgnoreCase("reader")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("correct password", "hash")).thenReturn(true);
        when(userRepository.findByIdForSessionUpdate(7L)).thenReturn(Optional.of(user));
        when(tokenCodec.generateToken()).thenReturn("raw-token");
        when(tokenCodec.hash("raw-token")).thenReturn("token-hash");
        when(tokenRepository.save(any(AuthToken.class))).thenAnswer(invocation -> {
            AuthToken token = invocation.getArgument(0);
            ReflectionTestUtils.setField(token, "id", 100L);
            token.onCreate();
            return token;
        });
        when(tokenRepository.findActiveSessionIds(eq(7L), any(), any(Pageable.class)))
                .thenReturn(retainedIds);

        AuthSession session = authService.login(
                new LoginRequest("reader", "correct password", ""),
                "192.0.2.1",
                "test browser"
        );

        assertThat(session.token()).isEqualTo("raw-token");
        assertThat(session.user().username()).isEqualTo("reader");
        InOrder order = inOrder(userRepository, tokenRepository);
        order.verify(userRepository).findLockedByUsernameIgnoreCase("reader");
        order.verify(userRepository).findByIdForSessionUpdate(7L);
        order.verify(tokenRepository).save(any(AuthToken.class));
        order.verify(tokenRepository).findActiveSessionIds(eq(7L), any(), any(Pageable.class));
        order.verify(tokenRepository).revokeActiveSessionsExcept(eq(7L), eq(retainedIds), any());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(tokenRepository).findActiveSessionIds(eq(7L), any(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void legacyEditorCannotUseArticleAuthoringEndpoints() {
        UserAccount editor = new UserAccount();
        ReflectionTestUtils.setField(editor, "id", 8L);
        editor.setUsername("legacy-editor");
        editor.setDisplayName("Legacy Editor");
        editor.setRole(UserRole.EDITOR);
        editor.setEnabled(true);
        AuthToken token = new AuthToken();
        token.setUser(editor);
        token.setExpiresAt(LocalDateTime.now().plusHours(1));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new jakarta.servlet.http.Cookie(AuthService.SESSION_COOKIE_NAME, "editor-token"));
        when(tokenCodec.hash("editor-token")).thenReturn("editor-token-hash");
        when(tokenRepository.findByTokenHashAndRevokedAtIsNull("editor-token-hash"))
                .thenReturn(Optional.of(token));

        assertThatThrownBy(() -> authService.requireAdmin(request))
                .hasMessage("需要管理员权限");
    }

    @Test
    void registrationConsumesEmailCodeAndCreatesVerifiedSessionWhenMailIsEnabled() {
        when(userRepository.existsByUsernameIgnoreCase("newreader")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("reader@example.com")).thenReturn(false);
        when(passwordEncoder.encode("strong-password")).thenReturn("encoded-password");
        when(accountRecoveryService.isEmailVerificationEnabled()).thenReturn(true);
        UserAccount[] savedUser = new UserAccount[1];
        when(userRepository.save(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 12L);
            ReflectionTestUtils.setField(user, "createdAt", LocalDateTime.now());
            ReflectionTestUtils.setField(user, "updatedAt", LocalDateTime.now());
            savedUser[0] = user;
            return user;
        });
        when(userRepository.findByIdForSessionUpdate(12L))
                .thenAnswer(ignored -> Optional.of(savedUser[0]));
        when(tokenCodec.generateToken()).thenReturn("raw-token");
        when(tokenCodec.hash("raw-token")).thenReturn("token-hash");
        when(tokenRepository.save(any(AuthToken.class))).thenAnswer(invocation -> {
            AuthToken token = invocation.getArgument(0);
            ReflectionTestUtils.setField(token, "id", 200L);
            token.onCreate();
            return token;
        });
        when(tokenRepository.findActiveSessionIds(eq(12L), any(), any(Pageable.class)))
                .thenReturn(List.of(200L));

        RegistrationResult result = authService.register(
                new RegistrationRequest(
                        "newreader", "New Reader", "reader@example.com",
                        "123456", "strong-password", "", true
                ),
                "192.0.2.10",
                "test browser"
        );

        assertThat(result.verificationRequired()).isFalse();
        assertThat(result.session()).isNotNull();
        assertThat(result.user().emailVerified()).isTrue();
        verify(registrationEmailCodeService).verifyAndConsume("reader@example.com", "123456");
        verify(accountRecoveryService, never()).sendVerification(12L);
    }

    @Test
    void unverifiedReaderCannotLoginWhenEmailVerificationIsEnabled() {
        UserAccount user = new UserAccount();
        user.setUsername("reader");
        user.setPasswordHash("hash");
        user.setRole(UserRole.USER);
        user.setEnabled(true);
        when(userRepository.findLockedByUsernameIgnoreCase("reader")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("correct password", "hash")).thenReturn(true);
        when(accountRecoveryService.isEmailVerificationEnabled()).thenReturn(true);

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("reader", "correct password", ""),
                "192.0.2.1",
                "test browser"
        )).hasMessageContaining("邮箱验证");
    }
}
