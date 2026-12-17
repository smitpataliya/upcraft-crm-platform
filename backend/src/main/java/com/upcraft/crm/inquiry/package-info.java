/**
 * Inquiries: incoming requests for contact that staff work through, before they become leads. This step covers the
 * manual entry, the list and the status flow; the engagement engine (notes, follow-ups, conversations, history) is
 * reached through the thin controller of this module. Other modules use only the types marked
 * {@code @NamedInterface("api")}; none uses this module yet. It may depend on the engagement engine, the master lists,
 * businesses, iam, audit and the shared kernel.
 */
@ApplicationModule(allowedDependencies = {"engagement::api", "master::api", "business::api", "iam::api", "audit::api",
        "common"})
package com.upcraft.crm.inquiry;

import org.springframework.modulith.ApplicationModule;
