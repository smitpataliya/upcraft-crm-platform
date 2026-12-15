package com.upcraft.crm.iam.security;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.UnauthorizedException;
import com.upcraft.crm.common.web.ProblemResponseWriter;
import com.upcraft.crm.platform.tenancy.TenantContextHolder;

/**
 * First confirms the login session behind the verified token is still alive (not logged out, reused,
 * expired, account disabled, business membership removed). Then binds the business of the token to the
 * request thread, so every database transaction of the request is bound to it (ADR-0008). An authenticated
 * request without a business
 * is refused here (ADR-0008 mitigation), except on the few paths that exist to choose one. The
 * binding is always removed when the request ends so a pooled thread never keeps a tenant. This filter
 * is created by the security configuration, not registered as a servlet filter bean, so it can only run
 * after the token has been verified.
 */
public class TenantContextFilter extends OncePerRequestFilter {

    private static final String AUTH_PATH_PREFIX = "/api/v1/auth/";
    private static final Set<String> TENANT_FREE_PATHS = Set.of("/api/v1/me");

    private final CurrentUserResolver currentUserResolver;
    private final ProblemResponseWriter problemResponseWriter;
    private final SessionValidityChecker sessionValidityChecker;

    /**
     * Creates the filter.
     *
     * @param currentUserResolver reads the claims of the verified token
     * @param problemResponseWriter writes the 401 or 403 body when the request is refused
     * @param sessionValidityChecker confirms the session, account and business behind the token are still valid
     */
    public TenantContextFilter(CurrentUserResolver currentUserResolver, ProblemResponseWriter problemResponseWriter,
            SessionValidityChecker sessionValidityChecker) {
        this.currentUserResolver = currentUserResolver;
        this.problemResponseWriter = problemResponseWriter;
        this.sessionValidityChecker = sessionValidityChecker;
    }

    /**
     * Binds the tenant for the request, or answers 403 when a business is required but not chosen.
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
        Optional<AuthenticatedUser> authenticatedUser;
        try {
            authenticatedUser = findAuthenticatedUser();
        } catch (UnauthorizedException malformedToken) {
            problemResponseWriter.write(response, malformedToken.getErrorCode());
            return;
        }
        if (authenticatedUser.isPresent() && !sessionValidityChecker.isSessionValid(authenticatedUser.get())) {
            problemResponseWriter.write(response, ErrorCode.UNAUTHENTICATED);
            return;
        }
        boolean hasTenant = authenticatedUser.flatMap(AuthenticatedUser::findTenantId).isPresent();
        if (authenticatedUser.isPresent() && !hasTenant && isTenantRequired(request)) {
            problemResponseWriter.write(response, ErrorCode.TENANT_NOT_SELECTED);
            return;
        }
        try {
            authenticatedUser.flatMap(AuthenticatedUser::findTenantId)
                    .ifPresent(TenantContextHolder::setCurrentTenantIdentifier);
            filterChain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
        }
    }

    /**
     * Reads the caller from the verified token, if the request has one.
     */
    private Optional<AuthenticatedUser> findAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthenticationToken) {
            return Optional.of(currentUserResolver.fromJwt(jwtAuthenticationToken.getToken()));
        }
        return Optional.empty();
    }

    /**
     * Only the auth endpoints and "me" work without a chosen business.
     */
    private boolean isTenantRequired(HttpServletRequest request) {
        String requestPath = request.getRequestURI();
        return !requestPath.startsWith(AUTH_PATH_PREFIX) && !TENANT_FREE_PATHS.contains(requestPath);
    }
}
