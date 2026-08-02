package com.example.blog.admin;

import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.common.ClientAddressResolver;
import com.example.blog.common.PageResponse;
import com.example.blog.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final AuditLogRepository auditRepository;
    private final UserService userService;
    private final ClientAddressResolver addressResolver;

    public AuditService(
            AuditLogRepository auditRepository,
            UserService userService,
            ClientAddressResolver addressResolver
    ) {
        this.auditRepository = auditRepository;
        this.userService = userService;
        this.addressResolver = addressResolver;
    }

    @Transactional
    public void record(
            AuthenticatedUser user,
            HttpServletRequest request,
            String action,
            String entityType,
            Object entityId,
            String details
    ) {
        AuditLog log = new AuditLog();
        log.setActor(userService.findAccount(user.id()));
        log.setActorName(user.displayName());
        log.setAction(limit(action, 80));
        log.setEntityType(limit(entityType, 40));
        log.setEntityId(entityId == null ? null : limit(String.valueOf(entityId), 80));
        log.setDetails(limit(details, 500));
        log.setIpAddress(addressResolver.resolve(request));
        auditRepository.save(log);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> list(int page, int size) {
        return PageResponse.from(
                auditRepository.findAllByOrderByCreatedAtDescIdDesc(
                        PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100))
                ),
                AuditLogResponse::from
        );
    }

    private String limit(String value, int size) {
        if (value == null) {
            return null;
        }
        return value.length() <= size ? value : value.substring(0, size);
    }
}
