package com.example.blog.post;

import com.example.blog.common.ClientAddressResolver;
import com.example.blog.common.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/posts")
public class PostController {
    private final PostService postService;
    private final ClientAddressResolver addressResolver;

    public PostController(
            PostService postService,
            ClientAddressResolver addressResolver
    ) {
        this.postService = postService;
        this.addressResolver = addressResolver;
    }

    @GetMapping
    public PageResponse<PostSummaryResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String tag,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return PageResponse.from(postService.findPublished(q, category, tag, page, size), PostSummaryResponse::from);
    }

    @GetMapping("/featured")
    public List<PostSummaryResponse> featured() {
        return postService.findFeatured().stream().map(PostSummaryResponse::from).toList();
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return postService.findCategories();
    }

    @GetMapping("/tags")
    public List<String> tags() {
        return postService.findTags();
    }

    @GetMapping("/archives")
    public List<PostArchivePeriod> archives() {
        return postService.findArchivePeriods();
    }

    @GetMapping("/archives/{year}/{month}")
    public PageResponse<PostSummaryResponse> archive(
            @PathVariable int year,
            @PathVariable int month,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return PageResponse.from(
                postService.findPublishedByPeriod(year, month, page, size),
                PostSummaryResponse::from
        );
    }

    @GetMapping("/authors/{name}")
    public PageResponse<PostSummaryResponse> author(
            @PathVariable String name,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return PageResponse.from(postService.findPublishedByAuthor(name, page, size), PostSummaryResponse::from);
    }

    @GetMapping("/stats")
    public PublicPostStatsResponse stats() {
        return postService.publicStats();
    }

    @GetMapping("/{id}")
    public PostDetailResponse detail(
            HttpServletRequest request,
            @PathVariable("id") String key,
            @RequestParam(defaultValue = "true") boolean track
    ) {
        return postService.findDetail(
                key,
                track,
                addressResolver.resolve(request),
                request.getHeader("User-Agent")
        );
    }

}
