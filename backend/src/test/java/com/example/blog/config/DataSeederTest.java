package com.example.blog.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.post.Post;
import com.example.blog.post.PostRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;

class DataSeederTest {
    @Test
    void existingSiteOnlyLoadsPostsMissingSeedDefaults() throws Exception {
        PostRepository repository = mock(PostRepository.class);
        Post legacy = new Post();
        legacy.setTitle("Vue legacy post");
        legacy.setSummary("Summary");
        legacy.setContent("Content");
        legacy.setAuthor("Author");
        legacy.setCategory(" ");
        legacy.setTags("");
        legacy.setCoverImageUrl(" ");
        when(repository.count()).thenReturn(12L);
        when(repository.findPostsMissingSeedDefaults(any(Pageable.class))).thenReturn(List.of(legacy));

        new DataSeeder(repository).run();

        assertThat(legacy.getCategory()).isEqualTo("技术");
        assertThat(legacy.getTags()).isEqualTo("Vue3, Spring Boot");
        assertThat(legacy.getFeatured()).isTrue();
        assertThat(legacy.getCoverImageUrl()).isEqualTo("/images/hero-anime-blue.jpg");
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findPostsMissingSeedDefaults(pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(500);
        verify(repository).saveAll(List.of(legacy));
        verify(repository, never()).findAll();
    }
}
