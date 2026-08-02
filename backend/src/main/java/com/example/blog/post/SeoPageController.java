package com.example.blog.post;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class SeoPageController {
    private static final String SITE_NAME = "村雨 · 计算机学习手记";
    private final PostService postService;
    private final Path frontendIndex;
    private final String baseUrl;

    public SeoPageController(
            PostService postService,
            @Value("${blog.site.frontend-index:../frontend/dist/index.html}") String frontendIndex,
            @Value("${blog.site.base-url:http://localhost:5173}") String baseUrl
    ) {
        this.postService = postService;
        this.frontendIndex = Paths.get(frontendIndex).toAbsolutePath().normalize();
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping(value = "/posts/{key}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> article(@PathVariable String key) throws IOException {
        try {
            Post post = postService.findPublicByKey(key);
            String canonical = baseUrl + "/posts/" + encodePath(post.getSlug());
            String image = imageUrl(post.getCoverImageUrl());
            String imageMeta = image == null ? "" : """
                    <meta property="og:image" content="%s">
                    <meta property="og:image:alt" content="%s">
                    <meta name="twitter:image" content="%s">
                    <meta name="twitter:image:alt" content="%s">
                    """.formatted(escape(image), escape(post.getTitle()), escape(image), escape(post.getTitle()));
            String meta = """
                    <meta name="description" content="%s">
                    <link rel="canonical" href="%s">
                    <meta property="og:type" content="article">
                    <meta property="og:site_name" content="村雨 · 计算机学习手记">
                    <meta property="og:locale" content="zh_CN">
                    <meta property="og:title" content="%s">
                    <meta property="og:description" content="%s">
                    <meta property="og:url" content="%s">
                    <meta name="twitter:card" content="summary_large_image">
                    <meta name="twitter:title" content="%s">
                    <meta name="twitter:description" content="%s">
                    %s
                    <script type="application/ld+json">%s</script>
                    """.formatted(
                    escape(post.getSummary()), escape(canonical), escape(post.getTitle()), escape(post.getSummary()),
                    escape(canonical), escape(post.getTitle()), escape(post.getSummary()), imageMeta,
                    articleJsonLd(post, canonical, image)
            );
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noCache())
                    .contentType(MediaType.TEXT_HTML)
                    .body(render(post.getTitle() + " · " + SITE_NAME, meta, articleFallback(post)));
        } catch (PostNotFoundException ex) {
            return ResponseEntity.status(404)
                    .contentType(MediaType.TEXT_HTML)
                    .body(render("文章不存在 · " + SITE_NAME, "<meta name=\"robots\" content=\"noindex\">", ""));
        }
    }

    @GetMapping(value = "/categories/{name}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> category(@PathVariable String name) throws IOException {
        return archive(name, "category");
    }

    @GetMapping(value = "/tags/{name}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> tag(@PathVariable String name) throws IOException {
        return archive(name, "tag");
    }

    @GetMapping(value = "/authors/{name}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> author(@PathVariable String name) throws IOException {
        return archive(name, "author");
    }

    @GetMapping(value = "/archives", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> archives() throws IOException {
        List<PostArchivePeriod> periods = postService.findArchivePeriods();
        String title = "文章归档";
        String description = "按年月浏览村雨的计算机学习、排障与实践记录。";
        String canonical = baseUrl + "/archives";
        String meta = collectionMeta(title, description, canonical, "CollectionPage");
        StringBuilder fallback = new StringBuilder("<main><h1>文章归档</h1><ul>");
        periods.forEach(period -> fallback.append("<li><a href=\"/archives/")
                .append(period.year()).append('/').append(period.month()).append("\">")
                .append(period.year()).append(" 年 ").append(period.month()).append(" 月（")
                .append(period.postCount()).append(" 篇）</a></li>"));
        fallback.append("</ul></main>");
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentType(MediaType.TEXT_HTML)
                .body(render(title + " · " + SITE_NAME, meta, fallback.toString()));
    }

    @GetMapping(value = "/archives/{year}/{month}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> periodArchive(@PathVariable int year, @PathVariable int month) throws IOException {
        if (year < 2000 || year > 9999 || month < 1 || month > 12) {
            return archiveNotFound();
        }
        Page<Post> page = postService.findPublishedByPeriod(year, month, 0, 50);
        if (page.isEmpty()) {
            return archiveNotFound();
        }
        String title = year + " 年 " + month + " 月文章归档";
        String description = "浏览村雨计算机学习手记在" + year + " 年 " + month + " 月发布的实践记录。";
        String canonical = baseUrl + "/archives/" + year + "/" + month;
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentType(MediaType.TEXT_HTML)
                .body(render(title + " · " + SITE_NAME, collectionMeta(title, description, canonical, "CollectionPage"),
                        archiveFallback(title, page.getContent())));
    }

    private ResponseEntity<String> archive(String name, String kind) throws IOException {
        String matched = switch (kind) {
            case "category" -> postService.findPublicCategoryName(name);
            case "tag" -> postService.findPublicTagName(name);
            case "author" -> postService.findPublicAuthorName(name);
            default -> null;
        };
        if (matched == null) {
            return ResponseEntity.status(404).contentType(MediaType.TEXT_HTML)
                    .body(render("归档不存在 · " + SITE_NAME, "<meta name=\"robots\" content=\"noindex\">", ""));
        }
        String segment = switch (kind) {
            case "category" -> "categories";
            case "tag" -> "tags";
            default -> "authors";
        };
        String label = switch (kind) {
            case "category" -> "分类";
            case "tag" -> "标签";
            default -> "作者";
        };
        String canonical = baseUrl + "/" + segment + "/" + encodePath(matched);
        String title = label + "：" + matched;
        String description = "浏览村雨计算机学习手记中" + label + "“" + matched + "”下的文章。";
        String meta = collectionMeta(title, description, canonical, "author".equals(kind) ? "ProfilePage" : "CollectionPage");
        List<Post> posts = "author".equals(kind)
                ? postService.findPublishedByAuthor(matched, 0, 50).getContent()
                : postService.findPublished(
                        null,
                        "category".equals(kind) ? matched : null,
                        "tag".equals(kind) ? matched : null,
                        0,
                        50
                ).getContent();
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentType(MediaType.TEXT_HTML)
                .body(render(title + " · " + SITE_NAME, meta, archiveFallback(title, posts)));
    }

    private ResponseEntity<String> archiveNotFound() throws IOException {
        return ResponseEntity.status(404).contentType(MediaType.TEXT_HTML)
                .body(render("归档不存在 · " + SITE_NAME, "<meta name=\"robots\" content=\"noindex\">", ""));
    }

    private String collectionMeta(String title, String description, String canonical, String schemaType) {
        String socialImage = baseUrl + "/og-computer-learning.jpg";
        return """
                <meta name="description" content="%s">
                <link rel="canonical" href="%s">
                <meta property="og:type" content="website">
                <meta property="og:site_name" content="村雨 · 计算机学习手记">
                <meta property="og:locale" content="zh_CN">
                <meta property="og:title" content="%s">
                <meta property="og:description" content="%s">
                <meta property="og:url" content="%s">
                <meta property="og:image" content="%s">
                <meta property="og:image:alt" content="村雨计算机学习手记：把折腾过的电脑写成可复用的经验">
                <meta name="twitter:card" content="summary_large_image">
                <meta name="twitter:image" content="%s">
                <meta name="twitter:image:alt" content="村雨计算机学习手记：把折腾过的电脑写成可复用的经验">
                <script type="application/ld+json">%s</script>
                """.formatted(
                escape(description), escape(canonical), escape(title), escape(description), escape(canonical),
                escape(socialImage), escape(socialImage),
                "{\"@context\":\"https://schema.org\",\"@type\":\"" + json(schemaType)
                        + "\",\"name\":\"" + json(title) + "\",\"description\":\"" + json(description)
                        + "\",\"url\":\"" + json(canonical) + "\"}"
        );
    }

    private String render(String title, String meta, String fallback) throws IOException {
        String template = Files.readString(frontendIndex, StandardCharsets.UTF_8);
        String startMarker = "<!--DEFAULT_META_START-->";
        String endMarker = "<!--DEFAULT_META_END-->";
        int start = template.indexOf(startMarker);
        int end = template.indexOf(endMarker);
        if (start >= 0 && end > start) {
            template = template.substring(0, start) + meta + template.substring(end + endMarker.length());
        }
        template = template.replace("<title>" + SITE_NAME + "</title>", "<title>" + escape(title) + "</title>");
        if (!fallback.isBlank()) {
            template = template.replace("<div id=\"app\"></div>", "<div id=\"app\">" + fallback + "</div>");
        }
        return template;
    }

    private String articleFallback(Post post) {
        return "<main><article><h1>" + escape(post.getTitle()) + "</h1><p>" + escape(post.getSummary())
                + "</p><pre>" + escape(post.getContent()) + "</pre></article></main>";
    }

    private String archiveFallback(String title, List<Post> posts) {
        StringBuilder html = new StringBuilder("<main><h1>").append(escape(title)).append("</h1><ul>");
        posts.forEach(post -> html.append("<li><a href=\"/posts/")
                .append(escape(encodePath(post.getSlug()))).append("\">")
                .append(escape(post.getTitle())).append("</a><p>")
                .append(escape(post.getSummary())).append("</p></li>"));
        return html.append("</ul></main>").toString();
    }

    private String articleJsonLd(Post post, String canonical, String image) {
        String published = post.getPublishedAt() == null ? post.getCreatedAt().toString() : post.getPublishedAt().toString();
        String imageProperty = image == null ? "" : "\"image\":\"" + json(image) + "\",";
        return "{" +
                "\"@context\":\"https://schema.org\",\"@graph\":[{" +
                "\"@type\":\"BlogPosting\"," +
                "\"headline\":\"" + json(post.getTitle()) + "\"," +
                "\"description\":\"" + json(post.getSummary()) + "\"," + imageProperty +
                "\"datePublished\":\"" + json(published) + "\"," +
                "\"dateModified\":\"" + json(post.getUpdatedAt().toString()) + "\"," +
                "\"author\":{\"@type\":\"Person\",\"name\":\"" + json(post.getAuthor())
                + "\",\"url\":\"" + json(baseUrl + "/authors/" + encodePath(post.getAuthor())) + "\"}," +
                "\"mainEntityOfPage\":\"" + json(canonical) + "\"},{" +
                "\"@type\":\"BreadcrumbList\",\"itemListElement\":[" +
                "{\"@type\":\"ListItem\",\"position\":1,\"name\":\"首页\",\"item\":\"" + json(baseUrl) + "\"}," +
                "{\"@type\":\"ListItem\",\"position\":2,\"name\":\"" + json(post.getTitle())
                + "\",\"item\":\"" + json(canonical) + "\"}]}]}";
    }

    private String imageUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.startsWith("/")) {
            return baseUrl + value;
        }
        return value.startsWith("https://") ? value : null;
    }

    private String encodePath(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private String json(String value) {
        if (value == null) return "";
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '\\' -> escaped.append("\\\\");
                case '"' -> escaped.append("\\\"");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                case '<' -> escaped.append("\\u003c");
                case '>' -> escaped.append("\\u003e");
                case '&' -> escaped.append("\\u0026");
                case '\u2028' -> escaped.append("\\u2028");
                case '\u2029' -> escaped.append("\\u2029");
                default -> {
                    if (character < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) character));
                    } else {
                        escaped.append(character);
                    }
                }
            }
        }
        return escaped.toString();
    }
}
