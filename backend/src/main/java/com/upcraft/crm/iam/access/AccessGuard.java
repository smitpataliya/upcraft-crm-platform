package com.upcraft.crm.iam.access;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Component;

import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;

/**
 * The one decision point behind {@link RequiresAccess}. Spring Security's method security calls it by the bean
 * name {@code accessGuard} before every annotated controller method. It never looks at role names: it asks what
 * the caller may do on the page. It fails closed: no business in the token, no active membership, an unknown
 * page or level, or any doubt means "no".
 */
@Slf4j
@NamedInterface("api")
@Component("accessGuard")
@RequiredArgsConstructor
public class AccessGuard {

    private final CurrentUserResolver currentUserResolver;
    private final CallerAccessProvider callerAccessProvider;

    /**
     * Decides whether the current caller may do what the endpoint needs.
     *
     * @param pageCode the endpoint's page, as the name of a {@link PageCode}
     * @param accessLevel the level the endpoint needs, as the name of an {@link AccessLevel}
     * @return true when allowed; false makes Spring Security answer 403
     */
    public boolean isAllowed(String pageCode, String accessLevel) {
        Optional<PageCode> page = PageCode.findByCode(pageCode);
        if (page.isEmpty()) {
            log.error("Access check refused: unknown page in an annotation. page={}", pageCode);
            return false;
        }
        AccessLevel requiredLevel;
        try {
            requiredLevel = AccessLevel.valueOf(accessLevel);
        } catch (IllegalArgumentException unknownLevel) {
            log.error("Access check refused: unknown level in an annotation. level={}", accessLevel);
            return false;
        }
        AuthenticatedUser authenticatedUser = currentUserResolver.requireCurrentUser();
        if (authenticatedUser.tenantId() == null) {
            return false;
        }
        boolean isAllowed = callerAccessProvider.provide(authenticatedUser.userId(), authenticatedUser.tenantId())
                .map(callerAccess -> callerAccess.allows(page.get(), requiredLevel))
                .orElse(false);
        if (!isAllowed) {
            log.info("Access refused. userId={}, tenantId={}, page={}, level={}",
                    authenticatedUser.userId(), authenticatedUser.tenantId(), pageCode, accessLevel);
        }
        return isAllowed;
    }

    /**
     * Lists the pages the current caller may read, for a list that spans several kinds of record and so cannot be
     * guarded by one annotation (the follow-up queue).
     *
     * @return the readable pages; none when the caller is not a member of the business bound to the request
     */
    public Set<PageCode> readablePages() {
        AuthenticatedUser authenticatedUser = currentUserResolver.requireCurrentUser();
        if (authenticatedUser.tenantId() == null) {
            return Set.of();
        }
        Optional<CallerAccess> callerAccess = callerAccessProvider.provide(authenticatedUser.userId(),
                authenticatedUser.tenantId());
        if (callerAccess.isEmpty()) {
            return Set.of();
        }
        return Arrays.stream(PageCode.values())
                .filter(pageCode -> callerAccess.get().allows(pageCode, AccessLevel.READ))
                .collect(Collectors.toUnmodifiableSet());
    }
}
