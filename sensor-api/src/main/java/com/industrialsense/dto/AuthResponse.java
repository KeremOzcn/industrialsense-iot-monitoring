package com.industrialsense.dto;

// expiresIn is in seconds per RFC 6750 §5.1
public record AuthResponse(String token, String tokenType, long expiresIn) {

    public static AuthResponse bearer(String token, long expiresInMs) {
        return new AuthResponse(token, "Bearer", expiresInMs / 1000);
    }
}
