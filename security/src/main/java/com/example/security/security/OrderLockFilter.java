package com.example.security.security;

import com.example.security.service.OrderLock;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Serialises a signed-in customer's changes to their order (anything but a read under /order):
 * see {@link OrderLock}. It sits after authentication and authorisation, so it knows who is
 * asking and never takes a lock for a request that is going to be refused anyway. It is created
 * by SecurityConfigure and is deliberately not a bean, so the servlet container does not also
 * register it ahead of Spring Security, where nobody is signed in yet.
 */
public class OrderLockFilter extends OncePerRequestFilter {

    private static final Set<String> CHANGING = Set.of("POST", "PUT", "DELETE");
    static final String BUSY_MESSAGE = "יש פעולה אחרת בהזמנה שלך שעדיין מתבצעת. נסו שוב בעוד רגע.";

    private final OrderLock lock;

    public OrderLockFilter(OrderLock lock) {
        this.lock = lock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        boolean orderPath = path.equals("/order") || path.startsWith("/order/");
        return !orderPath || !CHANGING.contains(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            chain.doFilter(request, response);
            return;
        }
        OrderLock.Handle held;
        try {
            held = lock.acquire(auth.getName());
        } catch (OrderLock.BusyException e) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            response.setContentType("text/plain;charset=UTF-8");
            response.getOutputStream().write(BUSY_MESSAGE.getBytes(StandardCharsets.UTF_8));
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            held.close();
        }
    }
}
