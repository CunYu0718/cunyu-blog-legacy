package com.example.blog.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/site")
public class SiteCapabilitiesController {
    private final boolean accountEmailEnabled;
    private final boolean newsletterEnabled;
    private final boolean commentNotificationsEnabled;
    private final boolean commentsEnabled;

    public SiteCapabilitiesController(
            @Value("${blog.account-email.enabled:false}") boolean accountEmailEnabled,
            @Value("${blog.newsletter.enabled:false}") boolean newsletterEnabled,
            @Value("${blog.notifications.enabled:false}") boolean commentNotificationsEnabled,
            @Value("${blog.comments.enabled:false}") boolean commentsEnabled
    ) {
        this.accountEmailEnabled = accountEmailEnabled;
        this.newsletterEnabled = newsletterEnabled;
        this.commentNotificationsEnabled = commentNotificationsEnabled;
        this.commentsEnabled = commentsEnabled;
    }

    @GetMapping("/capabilities")
    public SiteCapabilitiesResponse capabilities() {
        return new SiteCapabilitiesResponse(
                accountEmailEnabled,
                newsletterEnabled,
                commentNotificationsEnabled,
                commentsEnabled
        );
    }

    public record SiteCapabilitiesResponse(
            boolean accountEmailEnabled,
            boolean newsletterEnabled,
            boolean commentNotificationsEnabled,
            boolean commentsEnabled
    ) {
    }
}
