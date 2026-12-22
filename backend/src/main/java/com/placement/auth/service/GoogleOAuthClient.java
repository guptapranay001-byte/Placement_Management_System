package com.placement.auth.service;

/**
 * Abstraction for Google OAuth 2.0 token exchange and OIDC ID token verification.
 */
public interface GoogleOAuthClient {

    GoogleTokenResponse exchangeCodeForTokens(String code, String codeVerifier);

    GoogleIdTokenClaims verifyIdToken(String idToken, String expectedNonce);

    record GoogleTokenResponse(String idToken) {
    }

    record GoogleIdTokenClaims(
            String subject,
            String email,
            boolean emailVerified,
            String fullName
    ) {
    }
}
