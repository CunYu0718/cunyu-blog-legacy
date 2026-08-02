package com.example.blog.post;

import com.example.blog.common.ApiException;
import com.example.blog.user.UserAccount;
import com.example.blog.user.UserService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EditorDraftService {
    private static final Pattern KEY_PATTERN = Pattern.compile("(?:new|post-[1-9]\\d*)");
    private final EditorDraftRepository draftRepository;
    private final UserService userService;
    private final ObjectMapper objectMapper;

    public EditorDraftService(EditorDraftRepository draftRepository, UserService userService, ObjectMapper objectMapper) {
        this.draftRepository = draftRepository;
        this.userService = userService;
        this.objectMapper = objectMapper;
    }

    public EditorDraftResponse get(Long ownerId, String key) {
        validateKey(key);
        return draftRepository.findByOwnerIdAndDraftKey(ownerId, key)
                .map(this::response)
                .orElse(null);
    }

    @Transactional
    public EditorDraftResponse save(Long ownerId, String key, JsonNode payload) {
        validateKey(key);
        String serializedPayload = payload.toString();
        if (serializedPayload.length() > 1_000_000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "草稿内容过大");
        }
        EditorDraft draft = draftRepository.findByOwnerIdAndDraftKey(ownerId, key).orElseGet(() -> {
            UserAccount owner = userService.findAccount(ownerId);
            EditorDraft created = new EditorDraft();
            created.setOwner(owner);
            created.setDraftKey(key);
            return created;
        });
        draft.setPayload(serializedPayload);
        return response(draftRepository.save(draft));
    }

    @Transactional
    public void delete(Long ownerId, String key) {
        validateKey(key);
        draftRepository.deleteByOwnerIdAndDraftKey(ownerId, key);
    }

    private EditorDraftResponse response(EditorDraft draft) {
        try {
            return new EditorDraftResponse(draft.getDraftKey(), objectMapper.readTree(draft.getPayload()), draft.getUpdatedAt());
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "草稿数据损坏");
        }
    }

    private void validateKey(String key) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "草稿标识不合法");
        }
    }
}
