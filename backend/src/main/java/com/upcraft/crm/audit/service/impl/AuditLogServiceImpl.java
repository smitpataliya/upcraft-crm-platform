package com.upcraft.crm.audit.service.impl;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.repository.AuditLogRepository;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.common.util.UuidV7Generator;
import com.upcraft.crm.common.web.TraceIdFilter;

/**
 * Writes audit entries through {@link AuditLogRepository}. The entry gets the request's trace id from the logging
 * context so it can be matched with log lines and error responses.
 */
@Service
@RequiredArgsConstructor
public class AuditLogServiceImpl implements AuditLogService {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private final AuditLogRepository auditLogRepository;
    private final Clock applicationClock;

    /**
     * {@inheritDoc}
     */
    @Override
    public void record(UUID tenantId, UUID actorUserId, AuditAction auditAction, AuditEntityType auditEntityType,
            UUID entityId, Map<String, Object> changes) {
        auditLogRepository.insert(UuidV7Generator.generate(applicationClock.instant()), tenantId, actorUserId,
                auditAction.name(), auditEntityType.name(), entityId, JSON_MAPPER.writeValueAsString(changes),
                MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY), applicationClock.instant());
    }
}
