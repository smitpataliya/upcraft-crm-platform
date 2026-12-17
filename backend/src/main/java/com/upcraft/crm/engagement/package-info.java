/**
 * The engagement engine (ADR-0003, ADR-0017): the history timeline, notes and responsible persons that every parent
 * record shares (inquiry now; lead, deal and ticket later). A parent module registers one
 * {@code EngagementParentLookup} so the engine can check a parent without knowing the parent's module, and adds its own
 * thin controllers that guard each endpoint with the parent's page. Other modules use only the types marked
 * {@code @NamedInterface("api")}. It depends on iam (page codes and the member check), master (the list items that
 * follow-ups and conversations use), contact (the contacts they involve) and the shared kernel, never on a module that
 * owns a parent.
 */
@ApplicationModule(allowedDependencies = {"iam::api", "master::api", "contact::api", "common"})
package com.upcraft.crm.engagement;

import org.springframework.modulith.ApplicationModule;
