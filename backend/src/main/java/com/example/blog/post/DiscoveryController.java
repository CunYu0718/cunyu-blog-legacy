package com.example.blog.post;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DiscoveryController {
    private static final CacheControl DISCOVERY_CACHE = CacheControl.maxAge(Duration.ofMinutes(15)).cachePublic();
    private static final int SITEMAP_PAGE_SIZE = 50_000;

    private final PostService postService;
    private final String baseUrl;

    public DiscoveryController(
            PostService postService,
            @Value("${blog.site.base-url:http://localhost:5173}") String baseUrl
    ) {
        this.postService = postService;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap() {
        SitemapCounts counts = postService.sitemapCounts();
        StringBuilder xml = new StringBuilder(
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><sitemapindex xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">"
        );
        addSitemap(xml, baseUrl + "/sitemaps/static.xml");
        addSitemapPages(xml, "posts", counts.posts());
        addSitemapPages(xml, "categories", counts.categories());
        addSitemapPages(xml, "tags", counts.tags());
        addSitemapPages(xml, "authors", counts.authors());
        return xmlResponse(xml.append("</sitemapindex>").toString());
    }

    @GetMapping(value = "/sitemaps/static.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> staticSitemap() {
        StringBuilder xml = urlSet();
        addUrl(xml, baseUrl + "/", null);
        addUrl(xml, baseUrl + "/about", null);
        addUrl(xml, baseUrl + "/archives", null);
        return xmlResponse(xml.append("</urlset>").toString());
    }

    @GetMapping(value = "/sitemaps/posts-{page}.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> postSitemap(@PathVariable int page) {
        if (page < 1) {
            return ResponseEntity.notFound().build();
        }
        List<SitemapPostEntry> posts = postService.findSitemapEntries(page - 1, SITEMAP_PAGE_SIZE);
        if (posts.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        StringBuilder xml = urlSet();
        posts.forEach(post -> addUrl(xml, baseUrl + "/posts/" + encode(post.slug()), post.updatedAt()));
        return xmlResponse(xml.append("</urlset>").toString());
    }

    @GetMapping(value = "/sitemaps/categories-{page}.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> categorySitemap(@PathVariable int page) {
        if (page < 1) {
            return ResponseEntity.notFound().build();
        }
        List<String> categories = postService.findSitemapCategories(page - 1, SITEMAP_PAGE_SIZE);
        if (categories.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        StringBuilder xml = urlSet();
        categories.forEach(category -> addUrl(xml, baseUrl + "/categories/" + encode(category), null));
        return xmlResponse(xml.append("</urlset>").toString());
    }

    @GetMapping(value = "/sitemaps/tags-{page}.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> tagSitemap(@PathVariable int page) {
        if (page < 1) {
            return ResponseEntity.notFound().build();
        }
        List<String> tags = postService.findSitemapTags(page - 1, SITEMAP_PAGE_SIZE);
        if (tags.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        StringBuilder xml = urlSet();
        tags.forEach(tag -> addUrl(xml, baseUrl + "/tags/" + encode(tag), null));
        return xmlResponse(xml.append("</urlset>").toString());
    }

    @GetMapping(value = "/sitemaps/authors-{page}.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> authorSitemap(@PathVariable int page) {
        if (page < 1) {
            return ResponseEntity.notFound().build();
        }
        List<String> authors = postService.findSitemapAuthors(page - 1, SITEMAP_PAGE_SIZE);
        if (authors.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        StringBuilder xml = urlSet();
        authors.forEach(author -> addUrl(xml, baseUrl + "/authors/" + encode(author), null));
        return xmlResponse(xml.append("</urlset>").toString());
    }

    @GetMapping(value = {"/rss.xml", "/feed.xml"}, produces = "application/rss+xml")
    public ResponseEntity<String> rss() {
        List<RssPostEntry> posts = postService.findRssEntries();
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><rss version=\"2.0\"><channel>")
                .append("<title>村雨 · 计算机学习手记</title><link>").append(escape(baseUrl)).append("</link>")
                .append("<description>记录 Linux、编程、网络排障与服务部署中的可复用经验</description><language>zh-CN</language>");
        posts.forEach(post -> {
            String link = baseUrl + "/posts/" + encode(post.slug());
            xml.append("<item><title>").append(escape(post.title())).append("</title>")
                    .append("<link>").append(escape(link)).append("</link>")
                    .append("<guid isPermaLink=\"true\">").append(escape(link)).append("</guid>")
                    .append("<description>").append(escape(post.summary())).append("</description>")
                    .append("<pubDate>").append(rfcDate(post.publishedAt() == null ? post.createdAt() : post.publishedAt())).append("</pubDate>")
                    .append("</item>");
        });
        return ResponseEntity.ok()
                .cacheControl(DISCOVERY_CACHE)
                .contentType(MediaType.parseMediaType("application/rss+xml;charset=UTF-8"))
                .body(xml.append("</channel></rss>").toString());
    }

    private void addUrl(StringBuilder xml, String location, LocalDateTime modified) {
        xml.append("<url><loc>").append(escape(location)).append("</loc>");
        if (modified != null) {
            xml.append("<lastmod>").append(modified.toLocalDate()).append("</lastmod>");
        }
        xml.append("</url>");
    }

    private StringBuilder urlSet() {
        return new StringBuilder(
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">"
        );
    }

    private void addSitemapPages(StringBuilder xml, String section, long entries) {
        long pages = entries <= 0 ? 0 : ((entries - 1) / SITEMAP_PAGE_SIZE) + 1;
        for (long page = 1; page <= pages; page++) {
            addSitemap(xml, baseUrl + "/sitemaps/" + section + "-" + page + ".xml");
        }
    }

    private void addSitemap(StringBuilder xml, String location) {
        xml.append("<sitemap><loc>").append(escape(location)).append("</loc></sitemap>");
    }

    private ResponseEntity<String> xmlResponse(String body) {
        return ResponseEntity.ok()
                .cacheControl(DISCOVERY_CACHE)
                .contentType(MediaType.parseMediaType("application/xml;charset=UTF-8"))
                .body(body);
    }

    private String rfcDate(LocalDateTime value) {
        return DateTimeFormatter.RFC_1123_DATE_TIME.format(value.atZone(ZoneId.of("Asia/Shanghai")));
    }

    private String encode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
