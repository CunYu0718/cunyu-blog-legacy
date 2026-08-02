package com.example.blog.subscription;

import com.example.blog.auth.AccountActionRateLimiter;
import com.example.blog.common.ClientAddressResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {
    private final SubscriptionService subscriptionService;
    private final AccountActionRateLimiter rateLimiter;
    private final ClientAddressResolver addressResolver;

    public SubscriptionController(
            SubscriptionService subscriptionService,
            AccountActionRateLimiter rateLimiter,
            ClientAddressResolver addressResolver
    ) {
        this.subscriptionService = subscriptionService;
        this.rateLimiter = rateLimiter;
        this.addressResolver = addressResolver;
    }

    @PostMapping
    public ResponseEntity<Void> subscribe(HttpServletRequest servletRequest, @Valid @RequestBody SubscribeRequest request) {
        rateLimiter.consume(addressResolver.resolve(servletRequest), request.email());
        subscriptionService.subscribe(request);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/confirm")
    public ResponseEntity<Void> confirm(@Valid @RequestBody SubscriptionTokenRequest request) {
        subscriptionService.confirm(request.token());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/unsubscribe")
    public ResponseEntity<Void> unsubscribe(@Valid @RequestBody SubscriptionTokenRequest request) {
        subscriptionService.unsubscribe(request.token());
        return ResponseEntity.noContent().build();
    }
}
