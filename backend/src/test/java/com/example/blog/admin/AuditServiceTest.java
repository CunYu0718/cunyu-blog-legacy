package com.example.blog.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.common.ClientAddressResolver;
import com.example.blog.user.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

class AuditServiceTest {
    @Test
    void auditListUsesStableBoundedDatabasePagination() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        when(repository.findAllByOrderByCreatedAtDescIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        AuditService service = new AuditService(
                repository, mock(UserService.class), mock(ClientAddressResolver.class)
        );

        var response = service.list(-1, 500);

        assertThat(response.page()).isZero();
        assertThat(response.size()).isZero();
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAllByOrderByCreatedAtDescIdDesc(pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }
}
