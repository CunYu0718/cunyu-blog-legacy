package com.example.blog.auth;

import java.util.List;

public record TotpEnableResponse(List<String> recoveryCodes) {
}
