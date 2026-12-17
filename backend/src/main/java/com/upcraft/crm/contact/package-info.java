/**
 * CRM contacts. It reaches a business only through the business module's named interface.
 * It may depend on business, audit, iam and the shared kernel.
 */
@ApplicationModule(allowedDependencies = {"business::api", "audit::api", "iam::api", "common"})
package com.upcraft.crm.contact;

import org.springframework.modulith.ApplicationModule;
