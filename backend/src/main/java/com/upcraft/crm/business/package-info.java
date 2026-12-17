/**
 * CRM businesses. Other modules use only the types marked {@code @NamedInterface("api")}
 * (the lookup and dependents interfaces). It may depend on audit, iam and the shared kernel, never on contact.
 */
@ApplicationModule(allowedDependencies = {"audit::api", "iam::api", "common"})
package com.upcraft.crm.business;

import org.springframework.modulith.ApplicationModule;
