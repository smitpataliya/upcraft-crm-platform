package com.upcraft.crm.engagement.enums;

import org.springframework.modulith.NamedInterface;

/**
 * The history events the engagement engine writes itself. The constant's name is the stored value, so add constants and
 * never rename them. A parent module writes its own events (for example an inquiry being created) with its own codes.
 */
@NamedInterface("api")
public enum EngagementEventType {
    NOTE_ADDED,
    ASSIGNEE_ADDED,
    ASSIGNEE_REMOVED,
    FOLLOW_UP_CREATED,
    FOLLOW_UP_UPDATED,
    FOLLOW_UP_COMPLETED,
    FOLLOW_UP_RESCHEDULED,
    FOLLOW_UP_CANCELLED,
    COMMUNICATION_LOGGED,
    COMMUNICATION_UPDATED,
    COMMUNICATION_REMOVED
}
