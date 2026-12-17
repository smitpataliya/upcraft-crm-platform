package com.upcraft.crm.inquiry.enums;

/**
 * Where an inquiry came from. The database accepts exactly these values (check {@code ck_inquiry_source}). Only
 * {@link #MANUAL} is written in this step; the public form and the import arrive later.
 */
public enum InquirySource {
    MANUAL,
    WEBSITE_API,
    IMPORT
}
