package com.example.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.auth.AccountActionTokenRepository;
import com.example.blog.auth.AuthTokenRepository;
import com.example.blog.comment.CommentRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private AuthTokenRepository tokenRepository;
    @Mock private AccountActionTokenRepository actionTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CommentRepository commentRepository;

    @InjectMocks private UserService userService;

    @Test
    void adminUserListIsNewestFirstAndStrictlyBounded() {
        UserAccount user = new UserAccount();
        user.setUsername("reader");
        user.setDisplayName("Reader");
        user.setPasswordHash("hash");
        user.setRole(UserRole.USER);
        user.setEnabled(true);
        user.onCreate();
        when(userRepository.findAllByOrderByCreatedAtDescIdDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(0, 50), 51));

        var result = userService.findAll(-1, 500);

        assertThat(result.getContent()).singleElement()
                .extracting(UserResponse::username)
                .isEqualTo("reader");
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findAllByOrderByCreatedAtDescIdDesc(pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void lastEnabledAdminIsLockedBeforeADestructiveUpdate() {
        UserAccount admin = account(7L, "admin", UserRole.ADMIN, true);
        when(userRepository.findEnabledByRoleForUpdate(UserRole.ADMIN)).thenReturn(List.of(admin));
        when(userRepository.findById(7L)).thenReturn(java.util.Optional.of(admin));

        assertThatThrownBy(() -> userService.update(
                7L,
                9L,
                new UserUpdateRequest(null, null, null, UserRole.EDITOR, null)
        )).hasMessage("必须保留至少一个启用的管理员账号");

        InOrder order = inOrder(userRepository);
        order.verify(userRepository).findEnabledByRoleForUpdate(UserRole.ADMIN);
        order.verify(userRepository).findById(7L);
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void deletingAnAdminUsesTheSameSerializedInvariantCheck() {
        UserAccount first = account(7L, "first-admin", UserRole.ADMIN, true);
        UserAccount second = account(8L, "second-admin", UserRole.ADMIN, true);
        when(userRepository.findEnabledByRoleForUpdate(UserRole.ADMIN)).thenReturn(List.of(first, second));
        when(userRepository.findById(8L)).thenReturn(java.util.Optional.of(second));

        userService.delete(8L, 7L);

        InOrder order = inOrder(userRepository);
        order.verify(userRepository).findEnabledByRoleForUpdate(UserRole.ADMIN);
        order.verify(userRepository).findById(8L);
        verify(userRepository).deleteById(8L);
    }

    private UserAccount account(Long id, String username, UserRole role, boolean enabled) {
        UserAccount account = new UserAccount();
        ReflectionTestUtils.setField(account, "id", id);
        account.setUsername(username);
        account.setDisplayName(username);
        account.setPasswordHash("hash");
        account.setRole(role);
        account.setEnabled(enabled);
        account.onCreate();
        return account;
    }
}
