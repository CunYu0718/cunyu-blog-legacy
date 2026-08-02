package com.example.blog.upload;

import com.example.blog.auth.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/uploads")
public class UploadController {
    private final AuthService authService;
    private final UploadService uploadService;

    public UploadController(AuthService authService, UploadService uploadService) {
        this.authService = authService;
        this.uploadService = uploadService;
    }

    @PostMapping("/covers")
    public UploadResponse uploadCover(
            HttpServletRequest request,
            @RequestParam("file") MultipartFile file
    ) {
        authService.requireEditor(request);
        return uploadService.uploadCover(file);
    }

    @PostMapping("/images")
    public UploadResponse uploadContentImage(
            HttpServletRequest request,
            @RequestParam("file") MultipartFile file
    ) {
        authService.requireEditor(request);
        return uploadService.uploadContentImage(file);
    }
}
