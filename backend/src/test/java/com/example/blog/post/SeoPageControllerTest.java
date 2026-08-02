package com.example.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

class SeoPageControllerTest {
    @Test
    void jsonLdCannotBreakOutOfItsScriptElement(@TempDir Path tempDirectory) throws Exception {
        Path index = tempDirectory.resolve("index.html");
        Files.writeString(index, """
                <!doctype html><html><head>
                <!--DEFAULT_META_START--><meta name="description" content="default"><!--DEFAULT_META_END-->
                <title>村雨 · 计算机学习手记</title></head><body><div id="app"></div></body></html>
                """);
        Post post = new Post();
        post.setSlug("safe-post");
        post.setTitle("标题</script><img src=x>");
        post.setSummary("摘要\u2028下一行");
        post.setContent("正文");
        post.setAuthor("作者 & 编辑");
        post.setCategory("安全");
        post.setCoverImageUrl("/images/cover.jpg");
        post.setStatus(PostStatus.PUBLISHED);
        post.onCreate();

        PostService postService = mock(PostService.class);
        when(postService.findPublicByKey("safe-post")).thenReturn(post);
        SeoPageController controller = new SeoPageController(
                postService,
                index.toString(),
                "https://example.test"
        );

        String html = controller.article("safe-post").getBody();

        assertThat(html).doesNotContain("\"headline\":\"标题</script>");
        assertThat(html).contains("\"headline\":\"标题\\u003c/script\\u003e\\u003cimg src=x\\u003e\"");
        assertThat(html).contains("摘要\\u2028下一行");
        assertThat(html).contains("作者 \\u0026 编辑");
    }

    @Test
    void archiveChecksOnlyTheRequestedCanonicalName(@TempDir Path tempDirectory) throws Exception {
        Path index = tempDirectory.resolve("index.html");
        Files.writeString(index, """
                <!doctype html><html><head>
                <!--DEFAULT_META_START--><meta name="description" content="default"><!--DEFAULT_META_END-->
                <title>村雨 · 计算机学习手记</title></head><body><div id="app"></div></body></html>
                """);
        PostService postService = mock(PostService.class);
        when(postService.findPublicCategoryName("技术")).thenReturn("技术");
        when(postService.findPublished(any(), any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(Page.empty());
        SeoPageController controller = new SeoPageController(
                postService,
                index.toString(),
                "https://example.test"
        );

        String html = controller.category("技术").getBody();

        assertThat(html).contains("分类：技术", "https://example.test/categories/%E6%8A%80%E6%9C%AF");
        verify(postService).findPublicCategoryName("技术");
        verify(postService, never()).findCategories();
    }

    @Test
    void authorAndDateArchivesRenderIndexableFallbacks(@TempDir Path tempDirectory) throws Exception {
        Path index = tempDirectory.resolve("index.html");
        Files.writeString(index, """
                <!doctype html><html><head>
                <!--DEFAULT_META_START--><meta name="description" content="default"><!--DEFAULT_META_END-->
                <title>村雨 · 计算机学习手记</title></head><body><div id="app"></div></body></html>
                """);
        Post post = new Post();
        post.setSlug("archive-post");
        post.setTitle("归档文章");
        post.setSummary("归档摘要");
        post.setContent("正文");
        post.setAuthor("村雨");
        post.setCategory("技术");
        post.setCoverImageUrl("/images/cover.jpg");
        post.setStatus(PostStatus.PUBLISHED);
        post.onCreate();

        PostService postService = mock(PostService.class);
        when(postService.findPublicAuthorName("村雨")).thenReturn("村雨");
        when(postService.findPublishedByAuthor("村雨", 0, 50)).thenReturn(new PageImpl<>(List.of(post)));
        when(postService.findArchivePeriods()).thenReturn(List.of(new PostArchivePeriod(2026, 8, 1)));
        when(postService.findPublishedByPeriod(2026, 8, 0, 50)).thenReturn(new PageImpl<>(List.of(post)));
        SeoPageController controller = new SeoPageController(postService, index.toString(), "https://example.test");

        assertThat(controller.author("村雨").getBody())
                .contains("作者：村雨", "ProfilePage", "/posts/archive-post");
        assertThat(controller.archives().getBody())
                .contains("文章归档", "/archives/2026/8", "CollectionPage");
        assertThat(controller.periodArchive(2026, 8).getBody())
                .contains("2026 年 8 月文章归档", "/posts/archive-post", "CollectionPage");
        assertThat(controller.periodArchive(2026, 13).getStatusCode().value()).isEqualTo(404);
    }
}
