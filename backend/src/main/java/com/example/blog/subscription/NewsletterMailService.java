package com.example.blog.subscription;

import com.example.blog.post.PostPublishedEvent;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class NewsletterMailService {
    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String from;
    private final String baseUrl;

    public NewsletterMailService(
            JavaMailSender mailSender,
            @Value("${blog.newsletter.enabled:false}") boolean enabled,
            @Value("${blog.notifications.from:}") String from,
            @Value("${blog.site.base-url:http://localhost:5173}") String baseUrl
    ) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    public boolean isEnabled() { return enabled; }

    @Async
    public void sendConfirmation(String email, String token) {
        if (!enabled) return;
        String link = baseUrl + "/subscription?confirm=" + encode(token);
        send(email, "确认订阅村雨计算机学习手记", "请在 24 小时内确认订阅：\n\n" + link
                + "\n\n只有确认后才会收到新文章通知。");
    }

    @Async
    public void sendPublication(String email, String unsubscribeToken, PostPublishedEvent post) {
        if (!enabled) return;
        String postLink = baseUrl + "/posts/" + encode(post.slug());
        String unsubscribeLink = baseUrl + "/subscription?unsubscribe=" + encode(unsubscribeToken);
        send(email, "新文章：《" + post.title() + "》", post.summary() + "\n\n" + postLink
                + "\n\n不再接收：" + unsubscribeLink);
    }

    private void send(String recipient, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (!from.isBlank()) message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
