package com.example.blog.admin;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.post.EditorDraftRequest;
import com.example.blog.post.EditorDraftResponse;
import com.example.blog.post.EditorDraftService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/drafts")
public class EditorDraftController {
    private final AuthService authService;
    private final EditorDraftService draftService;

    public EditorDraftController(AuthService authService, EditorDraftService draftService) {
        this.authService = authService;
        this.draftService = draftService;
    }

    @GetMapping("/{key}")
    public ResponseEntity<EditorDraftResponse> get(HttpServletRequest request, @PathVariable String key) {
        AuthenticatedUser user = authService.requireEditor(request);
        EditorDraftResponse draft = draftService.get(user.id(), key);
        return draft == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(draft);
    }

    @PutMapping("/{key}")
    public EditorDraftResponse save(
            HttpServletRequest request,
            @PathVariable String key,
            @Valid @RequestBody EditorDraftRequest draftRequest
    ) {
        AuthenticatedUser user = authService.requireEditor(request);
        return draftService.save(user.id(), key, draftRequest.payload());
    }

    @DeleteMapping("/{key}")
    public ResponseEntity<Void> delete(HttpServletRequest request, @PathVariable String key) {
        AuthenticatedUser user = authService.requireEditor(request);
        draftService.delete(user.id(), key);
        return ResponseEntity.noContent().build();
    }
}
