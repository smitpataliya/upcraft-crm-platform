package com.upcraft.crm.iam.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.web.ProblemResponseWriter;
import com.upcraft.crm.iam.config.CrmSecurityProperties;

/**
 * Refuses oversized or length-less request bodies on the public auth endpoints before anything reads
 * or parses them. Login, refresh and logout bodies are a few hundred bytes, so a large body can only be
 * an attack on memory. Runs right after the trace id filter and before security, so it costs nothing.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthRequestSizeLimitFilter extends OncePerRequestFilter {

    private static final String AUTH_PATH_PREFIX = "/api/v1/auth/";

    private final ProblemResponseWriter problemResponseWriter;
    private final long maxBodyBytes;

    /**
     * Creates the filter.
     *
     * @param problemResponseWriter writes the 411 or 413 body
     * @param crmSecurityProperties holds the largest accepted body
     */
    public AuthRequestSizeLimitFilter(ProblemResponseWriter problemResponseWriter,
            CrmSecurityProperties crmSecurityProperties) {
        this.problemResponseWriter = problemResponseWriter;
        this.maxBodyBytes = crmSecurityProperties.authRequestMaxBytes();
    }

    /**
     * Only POST requests to the auth endpoints are checked.
     *
     * @param request the incoming request
     * @return true to skip the check
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !HttpMethod.POST.matches(request.getMethod()) || !request.getRequestURI().startsWith(AUTH_PATH_PREFIX);
    }

    /**
     * Answers 413 when the declared body is too large, and 411 when a body is sent without a declared
     * length (chunked), because its size could not be limited up front.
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
        long declaredLength = request.getContentLengthLong();
        if (declaredLength > maxBodyBytes) {
            problemResponseWriter.write(response, ErrorCode.PAYLOAD_TOO_LARGE);
            return;
        }
        if (declaredLength < 0 && request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null) {
            problemResponseWriter.write(response, ErrorCode.LENGTH_REQUIRED);
            return;
        }
        filterChain.doFilter(request, response);
    }
}
