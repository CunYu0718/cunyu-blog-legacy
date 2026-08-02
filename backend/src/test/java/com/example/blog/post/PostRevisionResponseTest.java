package com.example.blog.post;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PostRevisionResponseTest {
    @Test
    void deletedEditorsRemainReadableInRevisionHistory() {
        Post post = new Post();
        post.setTitle("历史标题");
        post.setSummary("历史摘要");
        post.setContent("历史正文");
        post.setAuthor("作者");
        post.setCategory("技术");
        post.setTags("Java");
        post.setCoverImageUrl("/images/cover.jpg");
        post.setFeatured(false);
        post.setStatus(PostStatus.DRAFT);

        PostRevision revision = PostRevision.capture(post, null);
        revision.onCreate();

        assertThat(PostRevisionResponse.from(revision).editorName()).isEqualTo("已删除用户");
    }
}
