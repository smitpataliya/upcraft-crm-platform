package com.upcraft.crm.engagement.enums;

import org.springframework.modulith.NamedInterface;

/**
 * Who started a conversation: the other side (INBOUND) or this business (OUTBOUND).
 */
@NamedInterface("api")
public enum CommunicationDirection {
    INBOUND,
    OUTBOUND
}
