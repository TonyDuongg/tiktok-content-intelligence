package com.tiktok.intelligence.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Rejects every request that lacks the per-launch token the desktop shell attaches.
 * Other local processes and websites can reach 127.0.0.1, but they cannot read this token.
 */
public class DesktopAccessTokenFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Desktop-Token";

    private final byte[] expected;

    public DesktopAccessTokenFilter(String token) {
        if (token == null || token.length() < 32) {
            throw new IllegalArgumentException("Desktop access token must contain at least 32 characters.");
        }
        this.expected = token.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (provided == null || !MessageDigest.isEqual(expected, provided.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        chain.doFilter(request, response);
    }
}
