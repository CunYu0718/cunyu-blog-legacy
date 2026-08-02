package com.example.blog.user;

import com.example.blog.auth.AuthTokenRepository;
import com.example.blog.auth.AccountActionTokenRepository;
import com.example.blog.auth.AccountActionType;
import com.example.blog.comment.CommentRepository;
import com.example.blog.common.ApiException;
import java.time.LocalDateTime;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final AuthTokenRepository tokenRepository;
    private final AccountActionTokenRepository actionTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final CommentRepository commentRepository;

    public UserService(
            UserRepository userRepository,
            AuthTokenRepository tokenRepository,
            AccountActionTokenRepository actionTokenRepository,
            PasswordEncoder passwordEncoder,
            CommentRepository commentRepository
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.actionTokenRepository = actionTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.commentRepository = commentRepository;
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> findAll(int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        return userRepository.findAllByOrderByCreatedAtDescIdDesc(pageable).map(UserResponse::from);
    }

    @Transactional
    public UserResponse create(UserCreateRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "用户名已存在");
        }
        String email = normalizeEmail(request.email());
        if (email != null && userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "邮箱已存在");
        }

        UserAccount user = new UserAccount();
        user.setUsername(username);
        user.setDisplayName(normalizeText(request.displayName(), username));
        user.setEmail(email);
        user.setEmailVerifiedAt(email == null ? null : LocalDateTime.now());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role() == null ? UserRole.VIEWER : request.role());
        user.setEnabled(request.enabled() == null || request.enabled());
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserResponse update(Long id, Long currentUserId, UserUpdateRequest request) {
        boolean mayRemoveEnabledAdmin = (request.role() != null && request.role() != UserRole.ADMIN)
                || Boolean.FALSE.equals(request.enabled());
        long enabledAdminCount = mayRemoveEnabledAdmin
                ? userRepository.findEnabledByRoleForUpdate(UserRole.ADMIN).size()
                : Long.MAX_VALUE;
        UserAccount user = findAccount(id);

        if (id.equals(currentUserId)) {
            if (request.role() != null && request.role() != UserRole.ADMIN) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "不能降低当前登录账号的权限");
            }
            if (Boolean.FALSE.equals(request.enabled())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "不能禁用当前登录账号");
            }
        }
        if (user.getRole() == UserRole.ADMIN
                && Boolean.TRUE.equals(user.getEnabled())
                && (request.role() != null && request.role() != UserRole.ADMIN
                || Boolean.FALSE.equals(request.enabled()))
                && enabledAdminCount <= 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "必须保留至少一个启用的管理员账号");
        }

        if (request.displayName() != null) {
            user.setDisplayName(normalizeText(request.displayName(), user.getUsername()));
        }
        if (request.email() != null) {
            String email = normalizeEmail(request.email());
            if (email != null && userRepository.existsByEmailIgnoreCaseAndIdNot(email, user.getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "邮箱已存在");
            }
            if (!Objects.equals(user.getEmail(), email)) {
                actionTokenRepository.deleteByUserIdAndType(user.getId(), AccountActionType.EMAIL_VERIFICATION);
            }
            user.setEmail(email);
            user.setEmailVerifiedAt(email == null ? null : LocalDateTime.now());
        }
        if (request.password() != null && !request.password().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.password()));
            tokenRepository.revokeActiveTokensForUser(user.getId(), java.time.LocalDateTime.now());
            actionTokenRepository.deleteByUserIdAndType(user.getId(), AccountActionType.PASSWORD_RESET);
        }
        if (request.role() != null) {
            user.setRole(request.role());
        }
        if (request.enabled() != null) {
            user.setEnabled(request.enabled());
        }

        return UserResponse.from(user);
    }

    @Transactional
    public void delete(Long id, Long currentUserId) {
        if (id.equals(currentUserId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "不能删除当前登录账号");
        }
        long enabledAdminCount = userRepository.findEnabledByRoleForUpdate(UserRole.ADMIN).size();
        UserAccount user = findAccount(id);
        if (user.getRole() == UserRole.ADMIN
                && Boolean.TRUE.equals(user.getEnabled())
                && enabledAdminCount <= 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "必须保留至少一个启用的管理员账号");
        }
        tokenRepository.deleteByUserId(id);
        commentRepository.anonymizeByUserId(id);
        userRepository.deleteById(id);
    }

    @Transactional
    public UserResponse updateProfile(Long id, AccountProfileRequest request) {
        UserAccount user = findAccount(id);
        String email = normalizeEmail(request.email());
        if (email == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "邮箱不能为空");
        }
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "邮箱已被其他账号使用");
        }
        user.setDisplayName(normalizeText(request.displayName(), user.getUsername()));
        if (!Objects.equals(user.getEmail(), email)) {
            actionTokenRepository.deleteByUserIdAndType(user.getId(), AccountActionType.EMAIL_VERIFICATION);
            user.setEmailVerifiedAt(null);
        }
        user.setEmail(email);
        return UserResponse.from(user);
    }

    @Transactional
    public void deleteOwnAccount(Long id, AccountDeleteRequest request) {
        UserAccount user = findAccount(id);
        if (user.getRole() != UserRole.USER) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "工作人员账号不能在个人中心注销");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "密码不正确");
        }
        commentRepository.anonymizeByUserId(id);
        tokenRepository.deleteByUserId(id);
        userRepository.delete(user);
    }

    public UserAccount findAccount(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "用户不存在"));
    }

    private String normalizeText(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase();
    }
}
