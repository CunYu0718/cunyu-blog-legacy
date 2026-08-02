package com.example.blog.comment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class CommentNotificationService {
    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String from;
    private final String adminEmail;
    private final String baseUrl;

    public CommentNotificationService(
            JavaMailSender mailSender,
            @Value("${blog.notifications.enabled:false}") boolean enabled,
            @Value("${blog.notifications.from:}") String from,
            @Value("${blog.notifications.admin-email:}") String adminEmail,
            @Value("${blog.site.base-url:http://localhost:5173}") String baseUrl
    ) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.adminEmail = adminEmail;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    public boolean isEnabled() {
        return enabled;
    }

    @Async
    public void notifyPending(CommentResponse comment) {
        if (!enabled || adminEmail.isBlank()) {
            return;
        }
        send(
                adminEmail,
                "有一条新评论待审核",
                comment.authorName() + " 评论了《" + comment.postTitle() + "》\n\n"
                        + comment.content() + "\n\n" + baseUrl + "/admin/comments"
        );
    }

    @Async
    public void notifyApproved(CommentResponse comment) {
        if (!enabled || comment.email() == null || comment.email().isBlank()) {
            return;
        }
        send(
                comment.email(),
                "你的评论已通过审核",
                "你在《" + comment.postTitle() + "》下的评论已经显示。\n\n"
                        + baseUrl + "/posts/" + comment.postId()
        );
    }

    @Async
    public void notifyReplyApproved(String email, String replyAuthor, String postTitle, Long postId) {
        if (!enabled || email == null || email.isBlank()) return;
        send(email, "你的评论收到了回复", replyAuthor + " 回复了你在《" + postTitle + "》下的评论。\n\n"
                + baseUrl + "/posts/" + postId);
    }

    private void send(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (!from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
