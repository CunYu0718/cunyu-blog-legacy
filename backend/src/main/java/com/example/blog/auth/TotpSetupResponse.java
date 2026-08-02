package com.example.blog.auth;

public record TotpSetupResponse(String secret, String provisioningUri) {
}
