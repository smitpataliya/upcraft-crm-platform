package com.upcraft.crm.contact.enums;

/**
 * The eight personality traits a contact can be marked with (doc 01 section 1.4, doc 09 row 15). The constant's name
 * is the stored value, so never rename one; the database also checks the stored values.
 */
public enum ContactTrait {
    ANALYTICAL,
    DECISIVE,
    RELATIONSHIP_FOCUSED,
    INNOVATIVE,
    DETAIL_ORIENTED,
    RESULTS_DRIVEN,
    COLLABORATIVE,
    RISK_TAKER
}
