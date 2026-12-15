package com.upcraft.crm.common.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import com.upcraft.crm.common.enums.RecordStatus;

/**
 * Stores {@link RecordStatus} as the small integer in the {@code status} column and reads it back,
 * so no raw status numbers appear in application code.
 */
@Converter
public class RecordStatusConverter implements AttributeConverter<RecordStatus, Short> {

    /**
     * Converts the enum into the column value.
     *
     * @param recordStatus the status to store
     * @return the number written to the database
     */
    @Override
    public Short convertToDatabaseColumn(RecordStatus recordStatus) {
        return (short) recordStatus.getValue();
    }

    /**
     * Converts the column value into the enum.
     *
     * @param databaseValue the number read from the database
     * @return the matching status
     */
    @Override
    public RecordStatus convertToEntityAttribute(Short databaseValue) {
        return RecordStatus.fromValue(databaseValue);
    }
}
