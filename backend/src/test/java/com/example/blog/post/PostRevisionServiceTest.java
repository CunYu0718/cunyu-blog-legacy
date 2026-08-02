package com.example.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.user.UserService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class PostRevisionServiceTest {
    @Mock private PostRevisionRepository revisionRepository;
    @Mock private PostRepository postRepository;
    @Mock private UserService userService;

    @InjectMocks private PostRevisionService revisionService;

    @Test
    void revisionHistoryIsStrictlyBounded() {
        PostRevisionResponse revision = new PostRevisionResponse(
                2L, 1L, "Editor", "Earlier title", PostStatus.DRAFT, LocalDateTime.now()
        );
        when(revisionRepository.findSummariesByPostId(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(revision), PageRequest.of(0, 30), 31));

        var result = revisionService.list(1L, -1, 500);

        assertThat(result.getContent()).containsExactly(revision);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(revisionRepository).findSummariesByPostId(eq(1L), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(30);
    }
}
