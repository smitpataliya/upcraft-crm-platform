package com.upcraft.crm.iam.access;

import java.util.Arrays;
import java.util.Optional;

import org.springframework.modulith.NamedInterface;

/**
 * Every page a role can be given access to (doc 10 section 3.1), as a compile-time list so an endpoint
 * names its page with a constant, not a string. The same list is stored in the {@code page} table (it is the
 * target of the matrix foreign key); {@code PageRegistryGuardTest} fails the build when the two differ.
 * Adding a page means adding a constant here and a row in a migration. Parked pages (Campaigns, Mail approvals,
 * Planner, Reports) have no constant.
 */
@NamedInterface("api")
public enum PageCode {

    DASHBOARD(PageGroup.CRM, "Dashboard", "Summary figures and follow-ups due", 10, false),
    INQUIRIES(PageGroup.CRM, "Inquiries", "Incoming inquiries before they become leads", 20, false),
    LEADS(PageGroup.CRM, "Leads", "Qualified prospects being worked", 30, false),
    DEALS(PageGroup.CRM, "Deals", "Open deals moving through the pipeline", 40, false),
    ARCHIVED_DEALS(PageGroup.CRM, "Archived deals", "Won, lost and closed deals", 50, false),
    BUSINESSES(PageGroup.CRM, "Businesses", "Customer and prospect organizations", 60, false),
    CONTACTS(PageGroup.CRM, "Contacts", "People at those organizations", 70, false),
    SUPPORT_TICKETS(PageGroup.SUPPORT, "Support tickets", "Support requests and their handling", 80, false),
    MESSAGE_TEMPLATES(PageGroup.MESSAGING, "Message templates", "Reusable message texts with variables", 90, false),
    BUSINESS_TYPES(PageGroup.MASTER_DATA, "Business types", "Master list of business types", 100, false),
    SERVICES(PageGroup.MASTER_DATA, "Services", "Master list of services", 110, false),
    QUERY_TYPES(PageGroup.MASTER_DATA, "Query types", "Master list of inquiry query types", 120, false),
    LEAD_STATUSES(PageGroup.MASTER_DATA, "Lead statuses", "Master list of lead statuses", 130, false),
    LEAD_SOURCES(PageGroup.MASTER_DATA, "Lead sources", "Master list of lead sources", 140, false),
    PIPELINES_AND_STAGES(PageGroup.MASTER_DATA, "Pipelines and stages", "Deal pipelines and their stages", 150, false),
    FOLLOW_UP_LISTS(PageGroup.MASTER_DATA, "Follow-up and communication lists",
            "Follow-up modes and communication lists", 160, false),
    CONTACT_LISTS(PageGroup.MASTER_DATA, "Contact lists", "Master lists used on contacts", 170, false),
    TICKET_LISTS(PageGroup.MASTER_DATA, "Ticket lists", "Master lists used on support tickets", 180, false),
    PRODUCTS_AND_SERVICES(PageGroup.MASTER_DATA, "Products and services",
            "Catalogue of what the business sells", 190, false),
    GEOGRAPHY(PageGroup.MASTER_DATA, "Geography", "Countries, states and cities", 200, false),
    USERS(PageGroup.SETTINGS, "Users", "Invite, change role and disable members", 210, true),
    ROLES_AND_ACCESS(PageGroup.SETTINGS, "Roles and access",
            "Create roles and set read and write per page", 220, true),
    API_KEYS(PageGroup.SETTINGS, "API keys and integrations", "Keys for the public API and integrations", 230, true),
    SENDER_ACCOUNTS(PageGroup.SETTINGS, "Sender accounts", "Email accounts messages are sent from", 240, false),
    NOTIFICATION_RULES(PageGroup.SETTINGS, "Notification rules", "Who is notified about what", 250, false),
    AUDIT_LOG(PageGroup.SETTINGS, "Audit log", "Record of security-relevant changes", 260, false),
    BUSINESS_SETTINGS(PageGroup.SETTINGS, "Business settings",
            "Name, address and other settings of the business", 270, false);

    private final PageGroup pageGroup;
    private final String displayName;
    private final String description;
    private final int sortOrder;
    private final boolean adminOnly;

    PageCode(PageGroup pageGroup, String displayName, String description, int sortOrder, boolean adminOnly) {
        this.pageGroup = pageGroup;
        this.displayName = displayName;
        this.description = description;
        this.sortOrder = sortOrder;
        this.adminOnly = adminOnly;
    }

    /**
     * Returns the section the page is listed under.
     *
     * @return the group
     */
    public PageGroup getPageGroup() {
        return pageGroup;
    }

    /**
     * Returns the name shown in the menu and the matrix.
     *
     * @return the display name
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Returns the short explanation shown in the matrix.
     *
     * @return the description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Returns the position in the menu and the matrix.
     *
     * @return the sort order
     */
    public int getSortOrder() {
        return sortOrder;
    }

    /**
     * Tells whether only the system ADMIN role may hold access to this page.
     *
     * @return true for Users, Roles and access, and API keys
     */
    public boolean isAdminOnly() {
        return adminOnly;
    }

    /**
     * Finds a page by the code a client sent.
     *
     * @param pageCode the code, exactly as listed (upper case)
     * @return the page, or empty when no such page exists
     */
    public static Optional<PageCode> findByCode(String pageCode) {
        return Arrays.stream(values()).filter(candidate -> candidate.name().equals(pageCode)).findFirst();
    }
}
