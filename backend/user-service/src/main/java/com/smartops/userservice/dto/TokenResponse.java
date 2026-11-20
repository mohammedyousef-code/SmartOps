package com.smartops.userservice.dto;

public record TokenResponse(String accessToken, String refreshToken, String tokenType,
                            long expiresIn, UserSummary user) {
}
