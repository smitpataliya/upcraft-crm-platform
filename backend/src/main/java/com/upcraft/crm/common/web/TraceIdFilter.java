package com.upcraft.crm.common.web;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request a trace id so a log line and an error response can be matched. A caller may
 * send its own id in {@code X-Trace-Id} (only plain letters, digits and dashes up to 64 characters are
 * accepted, so a header cannot inject log lines); otherwise a random id is made. The id is put in the
 * logging context and echoed in the response header. It runs first, before security.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String TRACE_ID_MDC_KEY = "traceId";

    private static final Pattern ACCEPTED_TRACE_ID = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    /**
     * Sets the trace id for the length of the request and always removes it again.
     *
     * @param request the incoming request
     * @param response the outgoing response
     * @param filterChain the rest of the chain
     * @throws ServletException when a later filter fails
     * @throws IOException when writing the response fails
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String suppliedTraceId = request.getHeader(TRACE_ID_HEADER);
        String traceId = suppliedTraceId != null && ACCEPTED_TRACE_ID.matcher(suppliedTraceId).matches()
                ? suppliedTraceId
                : UUID.randomUUID().toString();
        MDC.put(TRACE_ID_MDC_KEY, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TRACE_ID_MDC_KEY);
        }
    }
}
