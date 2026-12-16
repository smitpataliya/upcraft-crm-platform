package com.upcraft.crm.iam.config;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.web.ProblemResponseWriter;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.iam.security.SessionValidityChecker;
import com.upcraft.crm.iam.security.TenantContextFilter;

/**
 * The security filter chain (spring-security rule): stateless, default-deny, bearer-token
 * authentication, CORS allow-list, and problem+json for 401 and 403. Only login, refresh, logout
 * and accept-invitation are public. CSRF protection is off because no session cookie authenticates a request; the refresh
 * cookie is SameSite=Strict, POST-only and limited to the auth path.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(CrmSecurityProperties.class)
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String LOGIN_PATH = "/api/v1/auth/login";
    private static final String REFRESH_PATH = "/api/v1/auth/refresh";
    private static final String LOGOUT_PATH = "/api/v1/auth/logout";
    private static final String ACCEPT_INVITATION_PATH = "/api/v1/auth/accept-invitation";
    /** The only paths open without a token, all POST. Each must belong to a {@code @PublicEndpoint} method (tested). */
    public static final List<String> PUBLIC_POST_PATHS =
            List.of(LOGIN_PATH, REFRESH_PATH, LOGOUT_PATH, ACCEPT_INVITATION_PATH);

    private static final String BEARER_CHALLENGE = "Bearer";
    private static final long CORS_MAX_AGE_SECONDS = 3600L;

    private final ProblemResponseWriter problemResponseWriter;
    private final CurrentUserResolver currentUserResolver;
    private final SessionValidityChecker sessionValidityChecker;

    /**
     * Builds the filter chain.
     *
     * @param httpSecurity the builder supplied by Spring Security
     * @param jwtDecoder verifies access tokens
     * @param crmSecurityProperties holds the CORS allow-list
     * @return the configured chain
     * @throws Exception when the configuration is invalid
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity, JwtDecoder jwtDecoder,
            CrmSecurityProperties crmSecurityProperties) throws Exception {
        AuthenticationEntryPoint unauthenticatedHandler = (request, response, authenticationException) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, BEARER_CHALLENGE);
            problemResponseWriter.write(response, ErrorCode.UNAUTHENTICATED);
        };
        AccessDeniedHandler accessDeniedHandler = (request, response, accessDeniedException) ->
                problemResponseWriter.write(response, ErrorCode.ACCESS_DENIED);

        httpSecurity
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource(crmSecurityProperties)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST_PATHS.toArray(String[]::new)).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .bearerTokenResolver(buildBearerTokenResolver())
                        .jwt(jwt -> jwt.decoder(jwtDecoder))
                        .authenticationEntryPoint(unauthenticatedHandler)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(unauthenticatedHandler)
                        .accessDeniedHandler(accessDeniedHandler))
                .headers(Customizer.withDefaults())
                .addFilterAfter(new TenantContextFilter(currentUserResolver, problemResponseWriter,
                                sessionValidityChecker),
                        BearerTokenAuthenticationFilter.class);
        return httpSecurity.build();
    }

    /**
     * Reads the Bearer token from the Authorization header everywhere except on the four public auth
     * endpoints. Those never need a token, and an expired one sent by a client must not stop a refresh,
     * which is exactly the moment the client needs a new token.
     */
    private BearerTokenResolver buildBearerTokenResolver() {
        DefaultBearerTokenResolver defaultBearerTokenResolver = new DefaultBearerTokenResolver();
        return request -> isPublicAuthRequest(request) ? null : defaultBearerTokenResolver.resolve(request);
    }

    /**
     * True for POST requests to login, refresh, logout or accept-invitation.
     */
    private boolean isPublicAuthRequest(HttpServletRequest request) {
        String requestPath = request.getRequestURI();
        return HttpMethod.POST.matches(request.getMethod())
                && (LOGIN_PATH.equals(requestPath) || REFRESH_PATH.equals(requestPath) || LOGOUT_PATH.equals(requestPath)
                || ACCEPT_INVITATION_PATH.equals(requestPath));
    }

    /**
     * Builds the CORS rules from the configured origin allow-list. With no configured origins no
     * cross-origin call is allowed. Credentials are allowed only for the listed origins (never "*").
     */
    private CorsConfigurationSource corsConfigurationSource(CrmSecurityProperties crmSecurityProperties) {
        UrlBasedCorsConfigurationSource corsConfigurationSource = new UrlBasedCorsConfigurationSource();
        if (crmSecurityProperties.allowedOrigins().isEmpty()) {
            return corsConfigurationSource;
        }
        CorsConfiguration corsConfiguration = new CorsConfiguration();
        corsConfiguration.setAllowedOrigins(crmSecurityProperties.allowedOrigins());
        corsConfiguration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        corsConfiguration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Trace-Id"));
        corsConfiguration.setExposedHeaders(List.of("X-Trace-Id"));
        corsConfiguration.setAllowCredentials(true);
        corsConfiguration.setMaxAge(CORS_MAX_AGE_SECONDS);
        corsConfigurationSource.registerCorsConfiguration("/api/**", corsConfiguration);
        return corsConfigurationSource;
    }
}
