/**
 * Shared kernel used by every module: response and error shapes, base entity, validation, text and id helpers.
 * It is an open module, so other modules may use any of its types (ADR-0001). It must never depend on another module.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.upcraft.crm.common;

import org.springframework.modulith.ApplicationModule;
