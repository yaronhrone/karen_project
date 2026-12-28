package com.example.security.security;

import com.example.security.service.IdempotencyStore;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Stops the same order action from being carried out twice. Applies to adding to the cart
 * (POST /order/{id}, POST /order/box) and sending the order (PUT /order) when the client sends an
 * Idempotency-Key header: the first answer is remembered, and the same key again gets that answer
 * back (header Idempotent-Replayed: true) without doing the work again. Requests without the header
 * behave as before. Only successful answers are remembered, so a refused request can be retried.
 *
 * It runs inside {@link OrderLockFilter}, so two copies of one request arriving together are
 * taken one after the other and the second one finds the first one's answer. Like OrderLockFilter
 * it is created by SecurityConfigure and is not a bean.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    static final String HEADER = "Idempotency-Key";
    static final Pattern VALID_KEY = Pattern.compile("[A-Za-z0-9_-]{8,100}");
    static final String BAD_KEY_MESSAGE = "מפתח Idempotency-Key לא תקין";

    private final IdempotencyStore store;

    public IdempotencyFilter(IdempotencyStore store) {
        this.store = store;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !applies(request.getMethod(), request.getRequestURI())
                || request.getHeader(HEADER) == null;
    }

    static boolean applies(String method, String path) {
        if ("PUT".equals(method)) {
            return path.equals("/order");
        }
        if ("POST".equals(method)) {
            return path.equals("/order/box") || path.matches("/order/\\d+");
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            chain.doFilter(request, response);
            return;
        }
        String clientKey = request.getHeader(HEADER);
        if (!VALID_KEY.matcher(clientKey).matches()) {
            write(response, HttpServletResponse.SC_BAD_REQUEST, "text/plain;charset=UTF-8", BAD_KEY_MESSAGE, false);
            return;
        }
        // Per customer and per action, so one key can never replay somebody else's answer or another action's.
        String key = auth.getName().toLowerCase() + ":" + request.getMethod() + ":" + request.getRequestURI() + ":" + clientKey;

        IdempotencyStore.Stored earlier = store.find(key);
        if (earlier != null) {
            write(response, earlier.status(), earlier.contentType(), earlier.body(), true);
            return;
        }
        ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(request, wrapped);
            int status = wrapped.getStatus();
            if (status >= 200 && status < 300) {
                store.save(key, new IdempotencyStore.Stored(status, wrapped.getContentType(),
                        new String(wrapped.getContentAsByteArray(), StandardCharsets.UTF_8)));
            }
        } finally {
            wrapped.copyBodyToResponse();
        }
    }

    private static void write(HttpServletResponse response, int status, String contentType, String body, boolean replayed)
            throws IOException {
        response.setStatus(status);
        if (contentType != null && !contentType.isEmpty()) {
            response.setContentType(contentType);
        }
        if (replayed) {
            response.setHeader("Idempotent-Replayed", "true");
        }
        response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
    }
}
