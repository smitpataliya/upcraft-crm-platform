package com.upcraft.crm.inquiry.repository;

import java.util.UUID;

/**
 * One row of the summary query: how many live inquiries have one status item.
 */
public interface InquiryStatusCount {

    /**
     * The status item.
     *
     * @return the item id
     */
    UUID getStatusItemId();

    /**
     * How many live inquiries have it.
     *
     * @return the count
     */
    long getInquiryCount();
}
