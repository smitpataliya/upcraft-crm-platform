/**
 * Append-only audit log. Other modules use only the types marked {@code @NamedInterface("api")}
 * (the actions, the entity types and the log service). It may depend only on the shared kernel.
 */
@ApplicationModule(allowedDependencies = "common")
package com.upcraft.crm.audit;

import org.springframework.modulith.ApplicationModule;
