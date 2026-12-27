package com.gymdesk.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Establishes request correlation for logging and error responses:
 * <ul>
 *   <li>Generates a server-controlled request id, returned as {@code X-Request-ID}.</li>
 *   <li>Accepts a bounded, sanitized client operation id ({@code X-Operation-ID}) for
 *       cross-client correlation. Client-supplied ids are never trusted for authorization.</li>
 * </ul>
 * Puts both in the MDC and clears them in a finally block so pooled threads never
 * leak one request's context into another.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestCorrelationFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Request-ID";
    public static final String OPERATION_ID_HEADER = "X-Operation-ID";
    public static final String MDC_REQUEST_ID = "requestId";
    public static final String MDC_OPERATION_ID = "clientOperationId";

    private static final Pattern SAFE_ID = Pattern.compile("[^A-Za-z0-9._-]");
    private static final int MAX_CLIENT_ID_LENGTH = 64;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = "req-" + UUID.randomUUID();
        String clientOperationId = sanitize(request.getHeader(OPERATION_ID_HEADER));
        try {
            MDC.put(MDC_REQUEST_ID, requestId);
            if (clientOperationId != null) {
                MDC.put(MDC_OPERATION_ID, clientOperationId);
            }
            request.setAttribute(MDC_REQUEST_ID, requestId);
            response.setHeader(REQUEST_ID_HEADER, requestId);
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_REQUEST_ID);
            MDC.remove(MDC_OPERATION_ID);
        }
    }

    private static String sanitize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.length() > MAX_CLIENT_ID_LENGTH ? raw.substring(0, MAX_CLIENT_ID_LENGTH) : raw;
        return SAFE_ID.matcher(trimmed).replaceAll("_");
    }

    /** The current request id from the MDC, or a placeholder when outside a request. */
    public static String currentRequestId() {
        String id = MDC.get(MDC_REQUEST_ID);
        return id == null ? "req-none" : id;
    }
}
