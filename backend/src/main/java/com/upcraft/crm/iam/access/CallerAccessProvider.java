package com.upcraft.crm.iam.access;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.iam.entity.RoleEntity;
import com.upcraft.crm.iam.entity.RolePageAccessEntity;
import com.upcraft.crm.iam.enums.MembershipStatus;
import com.upcraft.crm.iam.repository.RolePageAccessRepository;
import com.upcraft.crm.iam.repository.RoleRepository;
import com.upcraft.crm.iam.repository.TenantMembershipRepository;

/**
 * Finds what a member may do in the business the request is bound to: the member's active membership, the role
 * on it, and the role's matrix. The answer comes from {@link CallerAccessCache} when a fresh one is remembered,
 * otherwise from one short read-only transaction (bound to the business, so Row-Level Security applies).
 * Anything missing (no active membership, role gone) gives no answer, and the caller is refused.
 */
@Component
public class CallerAccessProvider {

    private final TenantMembershipRepository tenantMembershipRepository;
    private final RoleRepository roleRepository;
    private final RolePageAccessRepository rolePageAccessRepository;
    private final CallerAccessCache callerAccessCache;
    private final TransactionTemplate readOnlyTransactionTemplate;

    /**
     * Creates the provider.
     *
     * @param tenantMembershipRepository finds the member's role
     * @param roleRepository reads the role
     * @param rolePageAccessRepository reads the role's matrix rows
     * @param callerAccessCache remembers recent answers
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public CallerAccessProvider(TenantMembershipRepository tenantMembershipRepository, RoleRepository roleRepository,
            RolePageAccessRepository rolePageAccessRepository, CallerAccessCache callerAccessCache,
            PlatformTransactionManager platformTransactionManager) {
        this.tenantMembershipRepository = tenantMembershipRepository;
        this.roleRepository = roleRepository;
        this.rolePageAccessRepository = rolePageAccessRepository;
        this.callerAccessCache = callerAccessCache;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
    }

    /**
     * Returns what the member may do in the business.
     *
     * @param userId the signed-in account
     * @param tenantId the business the request is bound to
     * @return the member's rights, or empty when the account has no active membership with a live role
     */
    public Optional<CallerAccess> provide(UUID userId, UUID tenantId) {
        Optional<CallerAccess> remembered = callerAccessCache.find(tenantId, userId);
        if (remembered.isPresent()) {
            return remembered;
        }
        Optional<CallerAccess> loaded = readOnlyTransactionTemplate.execute(
                transactionStatus -> loadFromDatabase(userId));
        loaded.ifPresent(callerAccess -> callerAccessCache.remember(tenantId, userId, callerAccess));
        return loaded;
    }

    /**
     * Reads the member's role and matrix inside the current transaction.
     */
    private Optional<CallerAccess> loadFromDatabase(UUID userId) {
        Optional<UUID> roleId = tenantMembershipRepository.findRoleIdOfActiveMember(userId, MembershipStatus.ACTIVE);
        if (roleId.isEmpty()) {
            return Optional.empty();
        }
        Optional<RoleEntity> roleEntity = roleRepository.findById(roleId.get());
        if (roleEntity.isEmpty()) {
            return Optional.empty();
        }
        RoleEntity role = roleEntity.get();
        Map<PageCode, PagePermission> permissions = new EnumMap<>(PageCode.class);
        if (!role.isSystemRole()) {
            List<RolePageAccessEntity> matrixRows = rolePageAccessRepository.findByRoleId(role.getId());
            for (RolePageAccessEntity matrixRow : matrixRows) {
                permissions.put(matrixRow.getPageCode(),
                        new PagePermission(matrixRow.isCanRead(), matrixRow.isCanWrite()));
            }
        }
        return Optional.of(new CallerAccess(role.getId(), role.getName(), role.isSystemRole(),
                role.getAccessVersion(), permissions));
    }
}
