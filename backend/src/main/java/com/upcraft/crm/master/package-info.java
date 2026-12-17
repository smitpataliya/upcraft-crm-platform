/**
 * Master data engine for simple lists (ADR-0016): the list definitions, each business's items, the seed that gives
 * every business its system items, and the maintenance endpoints. Other modules use only the types marked
 * {@code @NamedInterface("api")} (the type codes and the usage-counter interface they implement). It depends on iam
 * (the provisioning event, the access check and the current user), audit and the shared kernel, never on a module
 * that uses a list.
 */
@ApplicationModule(allowedDependencies = {"audit::api", "iam::api", "platform", "common"})
package com.upcraft.crm.master;

import org.springframework.modulith.ApplicationModule;
