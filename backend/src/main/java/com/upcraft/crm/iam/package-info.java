/**
 * Sign-in, sessions, roles, the page-access matrix, members and invitations. Other modules use only the types
 * marked {@code @NamedInterface("api")} (page codes, access levels, the access annotation and the current user).
 * It may depend on audit, notification, platform and the shared kernel, never on business or contact.
 */
@ApplicationModule(allowedDependencies = {"audit::api", "notification::api", "platform", "common"})
package com.upcraft.crm.iam;

import org.springframework.modulith.ApplicationModule;
