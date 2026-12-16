package com.upcraft.crm.iam.access;

/**
 * The sections the pages of the access matrix are grouped under (doc 10 section 3.1). The constant's
 * name is what the {@code page.page_group} column stores.
 */
public enum PageGroup {
    CRM,
    SUPPORT,
    MESSAGING,
    MASTER_DATA,
    SETTINGS
}
