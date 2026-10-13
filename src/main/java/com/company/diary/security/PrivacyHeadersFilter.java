package com.company.diary.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Headers that keep the diary to itself: no referrers to other sites, no camera, microphone, location
 * or screen capture for the page. Caching is already disabled by Spring Security.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PrivacyHeadersFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(final HttpServletRequest request, final HttpServletResponse response,
                                    final FilterChain chain) throws ServletException, IOException {
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Permissions-Policy",
                "camera=(), microphone=(), geolocation=(), display-capture=(), clipboard-read=()");
        chain.doFilter(request, response);
    }
}
