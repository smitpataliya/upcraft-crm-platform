package com.upcraft.crm.inquiry.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.inquiry.repository.InquiryNumberRepository;

/**
 * Writes the inquiry number people see: {@code INQ-} and the workspace's running count with at least six digits
 * (INQ-000001). Past 999999 the number simply gets longer.
 */
@Component
public class InquiryNumberGenerator {

    private static final String NUMBER_FORMAT = "INQ-%06d";

    private final InquiryNumberRepository inquiryNumberRepository;

    /**
     * Creates the generator.
     *
     * @param inquiryNumberRepository hands out the running count
     */
    public InquiryNumberGenerator(InquiryNumberRepository inquiryNumberRepository) {
        this.inquiryNumberRepository = inquiryNumberRepository;
    }

    /**
     * Takes the next number of a workspace. Must run inside the write transaction that stores the inquiry.
     *
     * @param tenantId the workspace
     * @return the number, for example INQ-000042
     */
    public String allocateNumber(UUID tenantId) {
        return String.format(NUMBER_FORMAT, inquiryNumberRepository.allocateNextValue(tenantId));
    }
}
