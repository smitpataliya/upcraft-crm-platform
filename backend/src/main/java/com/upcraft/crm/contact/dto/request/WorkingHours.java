package com.upcraft.crm.contact.dto.request;

import java.time.LocalTime;

/**
 * The one rule for working hours, shared by the create and update requests.
 */
final class WorkingHours {

    private WorkingHours() {
    }

    /**
     * Tells whether the two times are both missing, or both given with the start before the end.
     *
     * @param start the start, or null
     * @param end the end, or null
     * @return true when consistent
     */
    static boolean isConsistent(LocalTime start, LocalTime end) {
        if (start == null && end == null) {
            return true;
        }
        return start != null && end != null && start.isBefore(end);
    }
}
