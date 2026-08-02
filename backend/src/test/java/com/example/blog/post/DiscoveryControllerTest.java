package com.example.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class DiscoveryControllerTest {
    @Test
    void discoveryDocumentsAreEscapedUtf8AndPubliclyCacheable() {
        PostService postService = mock(PostService.class);
        LocalDateTime createdAt = LocalDateTime.of(2025, 8, 1, 10, 0);
        when(postService.sitemapCounts()).thenReturn(new SitemapCounts(50_001, 1, 1, 1));
        when(postService.findSitemapCategories(0, 50_000)).thenReturn(List.of("代码 & 工具"));
        when(postService.findSitemapTags(0, 50_000)).thenReturn(List.of("Java/Vue"));
        when(postService.findSitemapAuthors(0, 50_000)).thenReturn(List.of("村雨 & 编辑"));
        when(postService.findSitemapEntries(0, 50_000)).thenReturn(List.of(
                new SitemapPostEntry("hello world", LocalDateTime.of(2025, 8, 2, 9, 30))
        ));
        when(postService.findRssEntries()).thenReturn(List.of(
                new RssPostEntry("hello world", "A <title> & note", "A \"summary\"", null, createdAt)
        ));
        DiscoveryController controller = new DiscoveryController(postService, "https://example.test/");

        ResponseEntity<String> sitemap = controller.sitemap();
        ResponseEntity<String> staticSitemap = controller.staticSitemap();
        ResponseEntity<String> postSitemap = controller.postSitemap(1);
        ResponseEntity<String> categorySitemap = controller.categorySitemap(1);
        ResponseEntity<String> tagSitemap = controller.tagSitemap(1);
        ResponseEntity<String> authorSitemap = controller.authorSitemap(1);
        ResponseEntity<String> rss = controller.rss();

        assertThat(List.of(sitemap, staticSitemap, postSitemap, categorySitemap, tagSitemap, authorSitemap, rss))
                .allSatisfy(response -> assertThat(response.getHeaders().getCacheControl())
                        .contains("max-age=900", "public"));
        assertThat(sitemap.getHeaders().getContentType().toString()).isEqualTo("application/xml;charset=UTF-8");
        assertThat(sitemap.getBody())
                .contains("<sitemapindex")
                .contains("/sitemaps/static.xml")
                .contains("/sitemaps/posts-1.xml")
                .contains("/sitemaps/posts-2.xml")
                .contains("/sitemaps/categories-1.xml")
                .contains("/sitemaps/tags-1.xml")
                .contains("/sitemaps/authors-1.xml");
        assertThat(staticSitemap.getBody()).contains("<urlset", "<loc>https://example.test/</loc>", "/archives");
        assertThat(categorySitemap.getBody())
                .contains("/categories/%E4%BB%A3%E7%A0%81%20%26%20%E5%B7%A5%E5%85%B7");
        assertThat(tagSitemap.getBody()).contains("/tags/Java%2FVue");
        assertThat(authorSitemap.getBody()).contains("/authors/%E6%9D%91%E9%9B%A8%20%26%20%E7%BC%96%E8%BE%91");
        assertThat(postSitemap.getBody())
                .contains("/posts/hello%20world")
                .contains("<lastmod>2025-08-02</lastmod>");
        assertThat(controller.postSitemap(0).getStatusCode().value()).isEqualTo(404);
        assertThat(controller.postSitemap(99).getStatusCode().value()).isEqualTo(404);

        assertThat(rss.getHeaders().getCacheControl()).contains("max-age=900", "public");
        assertThat(rss.getHeaders().getContentType().toString()).isEqualTo("application/rss+xml;charset=UTF-8");
        assertThat(rss.getBody())
                .contains("<title>A &lt;title&gt; &amp; note</title>")
                .contains("<description>A &quot;summary&quot;</description>")
                .contains("/posts/hello%20world")
                .contains("<pubDate>");
    }
}
