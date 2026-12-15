package com.upcraft.crm.common.enums;

import java.util.Arrays;

/**
 * Lifecycle state of a database row (the {@code status} column present on every table). A deleted
 * row is never removed; it is marked {@link #DELETED} together with deleted_at and deleted_by.
 * Business states such as TRIAL or SUSPENDED live in their own columns, never here.
 */
public enum RecordStatus {

    ACTIVE(1),
    INACTIVE(0),
    DELETED(9);

    private final int value;

    RecordStatus(int value) {
        this.value = value;
    }

    /**
     * Returns the number stored in the database for this status.
     *
     * @return the column value
     */
    public int getValue() {
        return value;
    }

    /**
     * Converts a stored column value back into the enum.
     *
     * @param value the number read from the status column
     * @return the matching status
     * @throws IllegalArgumentException when the number is not a known status
     */
    public static RecordStatus fromValue(int value) {
        return Arrays.stream(values())
                .filter(recordStatus -> recordStatus.value == value)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown record status value " + value));
    }
}
