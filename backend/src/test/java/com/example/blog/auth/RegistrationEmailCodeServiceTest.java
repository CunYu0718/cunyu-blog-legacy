package com.example.blog.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.common.ApiException;
import com.example.blog.user.UserRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class RegistrationEmailCodeServiceTest {
    @Mock private RegistrationEmailCodeRepository codeRepository;
    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AccountMailService mailService;

    private RegistrationEmailCodeService service;

    @BeforeEach
    void setUp() {
        service = new RegistrationEmailCodeService(
                codeRepository, userRepository, passwordEncoder, mailService
        );
    }

    @Test
    void issuingCodeStoresOnlyAHashAndSendsSixDigits() {
        when(mailService.isEnabled()).thenReturn(true);
        when(codeRepository.findByEmailForUpdate("reader@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-code");

        service.sendCode(" Reader@example.com ");

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendRegistrationCode(eq("reader@example.com"), code.capture());
        assertThat(code.getValue()).matches("\\d{6}");
        ArgumentCaptor<RegistrationEmailCode> record = ArgumentCaptor.forClass(RegistrationEmailCode.class);
        verify(codeRepository).save(record.capture());
        assertThat(record.getValue().getCodeHash()).isEqualTo("encoded-code");
        assertThat(record.getValue().getExpiresAt()).isAfter(LocalDateTime.now().plusMinutes(9));
    }

    @Test
    void validCodeIsConsumedOnce() {
        RegistrationEmailCode record = record();
        when(codeRepository.findByEmailForUpdate("reader@example.com")).thenReturn(Optional.of(record));
        when(passwordEncoder.matches("123456", "encoded-code")).thenReturn(true);

        service.verifyAndConsume("reader@example.com", "123456");

        verify(codeRepository).delete(record);
    }

    @Test
    void invalidCodeCountsAttemptsAndReturnsGenericError() {
        RegistrationEmailCode record = record();
        when(codeRepository.findByEmailForUpdate("reader@example.com")).thenReturn(Optional.of(record));
        when(passwordEncoder.matches("000000", "encoded-code")).thenReturn(false);

        assertThatThrownBy(() -> service.verifyAndConsume("reader@example.com", "000000"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("错误或已过期");
        assertThat(record.getAttempts()).isEqualTo(1);
    }

    private RegistrationEmailCode record() {
        RegistrationEmailCode record = new RegistrationEmailCode();
        record.setEmail("reader@example.com");
        record.setCodeHash("encoded-code");
        record.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        record.resetAttempts();
        return record;
    }
}
