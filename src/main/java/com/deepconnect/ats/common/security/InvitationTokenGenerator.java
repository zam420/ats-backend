package com.deepconnect.ats.common.security;

import java.net.URI;
import java.security.SecureRandom;

import java.util.Base64;

public class InvitationTokenGenerator {

    private static final SecureRandom random = new SecureRandom();

    public static String generate(String frontendBaseUrl) {
        URI base = URI.create(frontendBaseUrl);
        boolean localHttp = "http".equalsIgnoreCase(base.getScheme())
                && ("localhost".equalsIgnoreCase(base.getHost()) || "127.0.0.1".equals(base.getHost()));
        if (base.getHost() == null || base.getUserInfo() != null || base.getQuery() != null || base.getFragment() != null
                || (!"https".equalsIgnoreCase(base.getScheme()) && !localHttp)) {
            throw new IllegalStateException("ats.invitation.frontend-base-url must be a trusted HTTPS URL");
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

}