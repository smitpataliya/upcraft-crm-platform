package com.upcraft.crm.iam.service.impl;

import java.time.Clock;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.enums.RecordStatus;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.iam.access.CallerAccessCache;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.PagePermission;
import com.upcraft.crm.iam.config.CrmSecurityProperties;
import com.upcraft.crm.iam.dto.request.CreateRoleRequestDTO;
import com.upcraft.crm.iam.dto.request.PageAccessRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateRoleAccessRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateRoleRequestDTO;
import com.upcraft.crm.iam.dto.response.PageAccessResponseDTO;
import com.upcraft.crm.iam.dto.response.RoleDetailResponseDTO;
import com.upcraft.crm.iam.dto.response.RoleSummaryResponseDTO;
import com.upcraft.crm.iam.entity.RoleEntity;
import com.upcraft.crm.iam.entity.RolePageAccessEntity;
import com.upcraft.crm.iam.repository.RoleMemberCountProjection;
import com.upcraft.crm.iam.repository.RolePageAccessRepository;
import com.upcraft.crm.iam.repository.RoleRepository;
import com.upcraft.crm.iam.repository.TenantMembershipRepository;
import com.upcraft.crm.iam.service.RoleService;

/**
 * Role and matrix management (doc 10, ADR-0012). Every write runs in one transaction bound to the business
 * (the request filter bound it), is checked against the role's version so two admins cannot silently overwrite each
 * other, writes its audit entry in the same transaction, and afterwards makes this server forget the business's
 * cached page rights so the change applies to the very next request here.
 */
@Slf4j
@Service
public class RoleServiceImpl implements RoleService {

    private static final String LEVEL_NONE = "NONE";
    private static final String LEVEL_READ = "READ";
    private static final String LEVEL_WRITE = "WRITE";

    private final RoleRepository roleRepository;
    private final RolePageAccessRepository rolePageAccessRepository;
    private final TenantMembershipRepository tenantMembershipRepository;
    private final AuditLogService auditLogService;
    private final CallerAccessCache callerAccessCache;
    private final CrmSecurityProperties crmSecurityProperties;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param roleRepository reads and writes roles
     * @param rolePageAccessRepository reads and writes matrix rows
     * @param tenantMembershipRepository counts the members of each role
     * @param auditLogService records every change
     * @param callerAccessCache forgotten for the business after a change
     * @param crmSecurityProperties holds the most roles a business may have
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public RoleServiceImpl(RoleRepository roleRepository, RolePageAccessRepository rolePageAccessRepository,
            TenantMembershipRepository tenantMembershipRepository, AuditLogService auditLogService,
            CallerAccessCache callerAccessCache, CrmSecurityProperties crmSecurityProperties, Clock applicationClock,
            PlatformTransactionManager platformTransactionManager) {
        this.roleRepository = roleRepository;
        this.rolePageAccessRepository = rolePageAccessRepository;
        this.tenantMembershipRepository = tenantMembershipRepository;
        this.auditLogService = auditLogService;
        this.callerAccessCache = callerAccessCache;
        this.crmSecurityProperties = crmSecurityProperties;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<RoleSummaryResponseDTO> listRoles() {
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            Map<UUID, Long> memberCounts = countMembersPerRole();
            return roleRepository.findAllByOrderByNameAsc().stream()
                    .map(roleEntity -> new RoleSummaryResponseDTO(roleEntity.getId(), roleEntity.getName(),
                            roleEntity.getDescription(), roleEntity.isSystemRole(),
                            memberCounts.getOrDefault(roleEntity.getId(), 0L), roleEntity.getVersion()))
                    .toList();
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public RoleDetailResponseDTO getRole(UUID roleId) {
        return readOnlyTransactionTemplate.execute(transactionStatus -> toDetail(loadRole(roleId)));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public RoleDetailResponseDTO createRole(CreateRoleRequestDTO createRoleRequestDTO, UUID actorUserId,
            UUID tenantId) {
        return executeRoleWrite(tenantId, () -> {
            RoleEntity roleEntity = saveNewRole(createRoleRequestDTO);
            auditLogService.record(tenantId, actorUserId, AuditAction.ROLE_CREATED, AuditEntityType.ROLE,
                    roleEntity.getId(), Map.of("name", roleEntity.getName()));
            return toDetail(roleEntity);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public RoleDetailResponseDTO cloneRole(UUID sourceRoleId, CreateRoleRequestDTO createRoleRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return executeRoleWrite(tenantId, () -> {
            RoleEntity sourceRole = loadRole(sourceRoleId);
            Map<PageCode, PagePermission> sourcePermissions = readPermissions(sourceRole);
            RoleEntity clonedRole = saveNewRole(createRoleRequestDTO);
            for (PageCode pageCode : PageCode.values()) {
                PagePermission sourcePermission = sourcePermissions.getOrDefault(pageCode, PagePermission.NONE);
                if (!pageCode.isAdminOnly() && (sourcePermission.canRead() || sourcePermission.canWrite())) {
                    saveMatrixRow(clonedRole.getId(), pageCode, sourcePermission);
                }
            }
            auditLogService.record(tenantId, actorUserId, AuditAction.ROLE_CLONED, AuditEntityType.ROLE,
                    clonedRole.getId(), Map.of("name", clonedRole.getName(), "sourceRoleId", sourceRoleId.toString()));
            return toDetail(clonedRole);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public RoleDetailResponseDTO updateRole(UUID roleId, UpdateRoleRequestDTO updateRoleRequestDTO, UUID actorUserId,
            UUID tenantId) {
        return executeRoleWrite(tenantId, () -> {
            RoleEntity roleEntity = loadRole(roleId);
            assertNotSystemRole(roleEntity);
            assertCurrentVersion(roleEntity, updateRoleRequestDTO.version());
            String newName = updateRoleRequestDTO.name().trim();
            String newDescription = cleanDescription(updateRoleRequestDTO.description());
            if (!newName.equalsIgnoreCase(roleEntity.getName()) && roleRepository.existsByNameIgnoreCase(newName)) {
                throw new ConflictException(ErrorCode.ROLE_NAME_TAKEN, "Role name already used. roleId=" + roleId);
            }
            Map<String, Object> changes = new LinkedHashMap<>();
            changes.put("beforeName", roleEntity.getName());
            changes.put("afterName", newName);
            roleEntity.setName(newName);
            roleEntity.setDescription(newDescription);
            flushRoleChange(roleEntity);
            auditLogService.record(tenantId, actorUserId, AuditAction.ROLE_UPDATED, AuditEntityType.ROLE, roleId,
                    changes);
            return toDetail(roleEntity);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public RoleDetailResponseDTO updateRoleAccess(UUID roleId, UpdateRoleAccessRequestDTO updateRoleAccessRequestDTO,
            UUID actorUserId, UUID tenantId) {
        Map<PageCode, PagePermission> requestedPermissions = parseRequestedMatrix(updateRoleAccessRequestDTO.pages());
        return executeRoleWrite(tenantId, () -> {
            RoleEntity roleEntity = loadRole(roleId);
            assertNotSystemRole(roleEntity);
            assertCurrentVersion(roleEntity, updateRoleAccessRequestDTO.version());
            Map<String, Object> changes = applyMatrix(roleEntity, requestedPermissions);
            if (!changes.isEmpty()) {
                roleEntity.setAccessVersion(roleEntity.getAccessVersion() + 1);
                flushRoleChange(roleEntity);
                auditLogService.record(tenantId, actorUserId, AuditAction.ROLE_ACCESS_CHANGED, AuditEntityType.ROLE,
                        roleId, changes);
            }
            return toDetail(roleEntity);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void deleteRole(UUID roleId, UUID actorUserId, UUID tenantId) {
        executeRoleWrite(tenantId, () -> {
            RoleEntity roleEntity = loadRole(roleId);
            assertNotSystemRole(roleEntity);
            if (tenantMembershipRepository.existsByRoleId(roleId)) {
                throw new ConflictException(ErrorCode.ROLE_IN_USE, "Role still has members. roleId=" + roleId);
            }
            roleEntity.setStatus(RecordStatus.DELETED);
            roleEntity.setDeletedAt(applicationClock.instant());
            roleEntity.setDeletedBy(actorUserId.toString());
            roleEntity.setAccessVersion(roleEntity.getAccessVersion() + 1);
            flushRoleChange(roleEntity);
            auditLogService.record(tenantId, actorUserId, AuditAction.ROLE_DELETED, AuditEntityType.ROLE, roleId,
                    Map.of("name", roleEntity.getName()));
            return null;
        });
    }

    /**
     * Runs a change in one write transaction, turns a lost optimistic-lock race into the 409 the editor expects,
     * and afterwards makes this server forget the business's cached rights (after the commit, so a request that
     * reads between the two cannot cache the old matrix for long).
     */
    private <ResultType> ResultType executeRoleWrite(UUID tenantId, Supplier<ResultType> roleChange) {
        try {
            return writeTransactionTemplate.execute(transactionStatus -> roleChange.get());
        } catch (ObjectOptimisticLockingFailureException lostRace) {
            throw new ConflictException(ErrorCode.ROLE_VERSION_CONFLICT, "Role changed concurrently");
        } finally {
            callerAccessCache.forgetBusiness(tenantId);
        }
    }

    /**
     * Checks the limits, then stores a new role with an empty matrix. A name clash that slips past the
     * pre-check (two requests at once) is caught by the database's unique index and gives the same answer.
     */
    private RoleEntity saveNewRole(CreateRoleRequestDTO createRoleRequestDTO) {
        if (roleRepository.count() >= crmSecurityProperties.maxRolesPerBusiness()) {
            throw new ConflictException(ErrorCode.ROLE_LIMIT_REACHED, "Role limit reached");
        }
        String roleName = createRoleRequestDTO.name().trim();
        if (roleRepository.existsByNameIgnoreCase(roleName)) {
            throw new ConflictException(ErrorCode.ROLE_NAME_TAKEN, "Role name already used");
        }
        RoleEntity roleEntity = new RoleEntity();
        roleEntity.setName(roleName);
        roleEntity.setDescription(cleanDescription(createRoleRequestDTO.description()));
        roleEntity.setSystemRole(false);
        try {
            return roleRepository.saveAndFlush(roleEntity);
        } catch (DataIntegrityViolationException nameClash) {
            throw new ConflictException(ErrorCode.ROLE_NAME_TAKEN, "Role name already used (unique index)");
        }
    }

    /**
     * Writes a role change to the database now, so a name clash or a lost version race surfaces here.
     */
    private void flushRoleChange(RoleEntity roleEntity) {
        try {
            roleRepository.saveAndFlush(roleEntity);
        } catch (DataIntegrityViolationException nameClash) {
            throw new ConflictException(ErrorCode.ROLE_NAME_TAKEN, "Role name already used (unique index)");
        }
    }

    /**
     * Turns the request rows into one permission per page and refuses anything that is not a valid matrix:
     * an unknown or repeated page, write without read, or any access on an admin-only page.
     */
    private Map<PageCode, PagePermission> parseRequestedMatrix(List<PageAccessRequestDTO> requestedRows) {
        Map<PageCode, PagePermission> requestedPermissions = new EnumMap<>(PageCode.class);
        for (PageAccessRequestDTO requestedRow : requestedRows) {
            PageCode pageCode = PageCode.findByCode(requestedRow.pageCode()).orElseThrow(
                    () -> new BadRequestException(ErrorCode.INVALID_ACCESS_MATRIX, "Unknown page in matrix"));
            if (requestedPermissions.containsKey(pageCode)) {
                throw new BadRequestException(ErrorCode.INVALID_ACCESS_MATRIX, "Page listed twice: " + pageCode);
            }
            if (requestedRow.write() && !requestedRow.read()) {
                throw new BadRequestException(ErrorCode.INVALID_ACCESS_MATRIX, "Write without read: " + pageCode);
            }
            if (pageCode.isAdminOnly() && (requestedRow.read() || requestedRow.write())) {
                throw new BadRequestException(ErrorCode.PAGE_NOT_GRANTABLE, "Admin-only page granted: " + pageCode);
            }
            requestedPermissions.put(pageCode, new PagePermission(requestedRow.read(), requestedRow.write()));
        }
        return requestedPermissions;
    }

    /**
     * Brings the stored rows of the role to the requested matrix (a page not requested becomes no access) and
     * returns what changed, page by page, as before and after levels. Rows are never deleted, only updated.
     */
    private Map<String, Object> applyMatrix(RoleEntity roleEntity, Map<PageCode, PagePermission> requested) {
        Map<PageCode, RolePageAccessEntity> storedRows = new EnumMap<>(PageCode.class);
        for (RolePageAccessEntity storedRow : rolePageAccessRepository.findByRoleId(roleEntity.getId())) {
            storedRows.put(storedRow.getPageCode(), storedRow);
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        for (PageCode pageCode : PageCode.values()) {
            PagePermission wanted = requested.getOrDefault(pageCode, PagePermission.NONE);
            RolePageAccessEntity storedRow = storedRows.get(pageCode);
            PagePermission current = storedRow == null
                    ? PagePermission.NONE
                    : new PagePermission(storedRow.isCanRead(), storedRow.isCanWrite());
            if (wanted.equals(current)) {
                continue;
            }
            if (storedRow == null) {
                saveMatrixRow(roleEntity.getId(), pageCode, wanted);
            } else {
                storedRow.setCanRead(wanted.canRead());
                storedRow.setCanWrite(wanted.canWrite());
                rolePageAccessRepository.save(storedRow);
            }
            changes.put(pageCode.name(), Map.of("before", levelOf(current), "after", levelOf(wanted)));
        }
        return changes;
    }

    /**
     * Stores one new matrix row.
     */
    private void saveMatrixRow(UUID roleId, PageCode pageCode, PagePermission pagePermission) {
        RolePageAccessEntity matrixRow = new RolePageAccessEntity();
        matrixRow.setRoleId(roleId);
        matrixRow.setPageCode(pageCode);
        matrixRow.setCanRead(pagePermission.canRead());
        matrixRow.setCanWrite(pagePermission.canWrite());
        rolePageAccessRepository.save(matrixRow);
    }

    /**
     * Names the level of a permission for the audit log: NONE, READ or WRITE.
     */
    private String levelOf(PagePermission pagePermission) {
        if (pagePermission.canWrite()) {
            return LEVEL_WRITE;
        }
        return pagePermission.canRead() ? LEVEL_READ : LEVEL_NONE;
    }

    /**
     * Returns the role, or 404 when it does not exist in this business (another business's role is hidden by
     * Row-Level Security and looks exactly the same).
     */
    private RoleEntity loadRole(UUID roleId) {
        return roleRepository.findById(roleId).orElseThrow(
                () -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "No such role. roleId=" + roleId));
    }

    /**
     * The Admin role holds every page and cannot be renamed, edited or deleted.
     */
    private void assertNotSystemRole(RoleEntity roleEntity) {
        if (roleEntity.isSystemRole()) {
            throw new ConflictException(ErrorCode.SYSTEM_ROLE_READ_ONLY,
                    "The system role cannot be changed. roleId=" + roleEntity.getId());
        }
    }

    /**
     * Refuses a change made from an outdated copy of the role.
     */
    private void assertCurrentVersion(RoleEntity roleEntity, Long requestedVersion) {
        if (requestedVersion == null || roleEntity.getVersion() != requestedVersion) {
            throw new ConflictException(ErrorCode.ROLE_VERSION_CONFLICT,
                    "Outdated role version. roleId=" + roleEntity.getId());
        }
    }

    /**
     * Blank descriptions are stored as no description.
     */
    private String cleanDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }

    /**
     * Reads the permissions a role holds: every page for the Admin role, the stored rows otherwise.
     */
    private Map<PageCode, PagePermission> readPermissions(RoleEntity roleEntity) {
        Map<PageCode, PagePermission> permissions = new EnumMap<>(PageCode.class);
        if (roleEntity.isSystemRole()) {
            for (PageCode pageCode : PageCode.values()) {
                permissions.put(pageCode, PagePermission.FULL);
            }
            return permissions;
        }
        for (RolePageAccessEntity storedRow : rolePageAccessRepository.findByRoleId(roleEntity.getId())) {
            permissions.put(storedRow.getPageCode(), new PagePermission(storedRow.isCanRead(), storedRow.isCanWrite()));
        }
        return permissions;
    }

    /**
     * Counts the members of every role of the business, by role id.
     */
    private Map<UUID, Long> countMembersPerRole() {
        Map<UUID, Long> memberCounts = new HashMap<>();
        for (RoleMemberCountProjection memberCount : tenantMembershipRepository.countMembersPerRole()) {
            memberCounts.put(memberCount.getRoleId(), memberCount.getMemberCount());
        }
        return memberCounts;
    }

    /**
     * Builds the editor view of a role: one matrix row per page of the registry.
     */
    private RoleDetailResponseDTO toDetail(RoleEntity roleEntity) {
        Map<PageCode, PagePermission> permissions = readPermissions(roleEntity);
        List<PageAccessResponseDTO> pageRows = Arrays.stream(PageCode.values())
                .map(pageCode -> {
                    PagePermission pagePermission = permissions.getOrDefault(pageCode, PagePermission.NONE);
                    return new PageAccessResponseDTO(pageCode.name(), pagePermission.canRead(),
                            pagePermission.canWrite());
                })
                .toList();
        long memberCount = countMembersPerRole().getOrDefault(roleEntity.getId(), 0L);
        return new RoleDetailResponseDTO(roleEntity.getId(), roleEntity.getName(), roleEntity.getDescription(),
                roleEntity.isSystemRole(), memberCount, roleEntity.getVersion(), pageRows);
    }
}
