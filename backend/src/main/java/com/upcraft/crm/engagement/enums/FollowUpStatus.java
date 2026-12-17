package com.upcraft.crm.engagement.enums;

import org.springframework.modulith.NamedInterface;

/**
 * Where a follow-up stands (ADR-0017 decision 5). A fixed list, not a master list, because "overdue" depends on it.
 * SCHEDULED is open; the other three are final. "Overdue" is not a status: it is a scheduled follow-up whose time has
 * passed, and it is computed when read.
 */
@NamedInterface("api")
public enum FollowUpStatus {
    SCHEDULED,
    COMPLETED,
    /** Replaced by a new follow-up on another date; the new one points back at this one. */
    RESCHEDULED,
    CANCELLED
}
