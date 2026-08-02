package com.example.blog.auth;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class AccountMailService {
    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String from;
    private final String baseUrl;

    public AccountMailService(
            JavaMailSender mailSender,
            @Value("${blog.account-email.enabled:false}") boolean enabled,
            @Value("${blog.notifications.from:}") String from,
            @Value("${blog.site.base-url:http://localhost:5173}") String baseUrl
    ) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    public boolean isEnabled() {
        return enabled;
    }

    @Async
    public void sendVerification(String email, String token) {
        if (!enabled) return;
        String link = baseUrl + "/verify-email?token=" + encode(token);
        send(email, "验证你的村雨计算机学习手记邮箱", "请在 24 小时内打开下面的链接完成邮箱验证：\n\n" + link);
    }

    @Async
    public void sendRegistrationCode(String email, String code) {
        if (!enabled) return;
        send(email, "你的村雨手记注册验证码", "你的注册验证码是：" + code
                + "\n\n验证码在 10 分钟内有效，请勿转发给他人。如果不是你本人操作，请忽略这封邮件。");
    }

    @Async
    public void sendPasswordReset(String email, String token) {
        if (!enabled) return;
        String link = baseUrl + "/reset-password?token=" + encode(token);
        send(email, "重置你的村雨计算机学习手记密码", "请在 30 分钟内打开下面的链接设置新密码：\n\n" + link
                + "\n\n如果不是你本人操作，请忽略这封邮件。");
    }

    private void send(String recipient, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (!from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
