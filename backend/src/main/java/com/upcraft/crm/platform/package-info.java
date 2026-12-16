/**
 * Platform plumbing used by every module: the tenant binding of each transaction (ADR-0002, ADR-0008).
 * It is an open module, so other modules may use any of its types. It must never depend on another module.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.upcraft.crm.platform;

import org.springframework.modulith.ApplicationModule;
