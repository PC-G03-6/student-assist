package ro.studentassist.auth.dto;

import ro.studentassist.auth.AuthenticatedUser;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        long accessTokenExpiresAt,
        long refreshTokenExpiresAt,
        AuthenticatedUser user) {
}
