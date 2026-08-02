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

    public SiteCapabilitiesController(
            @Value("${blog.account-email.enabled:false}") boolean accountEmailEnabled,
            @Value("${blog.newsletter.enabled:false}") boolean newsletterEnabled,
            @Value("${blog.notifications.enabled:false}") boolean commentNotificationsEnabled
    ) {
        this.accountEmailEnabled = accountEmailEnabled;
        this.newsletterEnabled = newsletterEnabled;
        this.commentNotificationsEnabled = commentNotificationsEnabled;
    }

    @GetMapping("/capabilities")
    public SiteCapabilitiesResponse capabilities() {
        return new SiteCapabilitiesResponse(
                accountEmailEnabled,
                newsletterEnabled,
                commentNotificationsEnabled
        );
    }

    public record SiteCapabilitiesResponse(
            boolean accountEmailEnabled,
            boolean newsletterEnabled,
            boolean commentNotificationsEnabled
    ) {
    }
}
