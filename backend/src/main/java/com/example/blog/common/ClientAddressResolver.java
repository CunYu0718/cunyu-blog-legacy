package com.example.blog.common;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.springframework.stereotype.Component;

@Component
public class ClientAddressResolver {
    public String resolve(HttpServletRequest request) {
        String remoteAddress = normalize(request.getRemoteAddr());
        if (isLoopback(remoteAddress)) {
            String realAddress = normalize(request.getHeader("X-Real-IP"));
            if (isValidAddress(realAddress)) {
                return realAddress;
            }
        }
        return isValidAddress(remoteAddress) ? remoteAddress : "unknown";
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        String normalized = value.trim();
        return normalized.length() > 64 ? "" : normalized;
    }

    private boolean isLoopback(String value) {
        try {
            return !value.isBlank() && InetAddress.getByName(value).isLoopbackAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    private boolean isValidAddress(String value) {
        if (value.isBlank() || value.contains(",") || value.contains(" ")) {
            return false;
        }
        try {
            InetAddress.getByName(value);
            return true;
        } catch (UnknownHostException ex) {
            return false;
        }
    }
}
