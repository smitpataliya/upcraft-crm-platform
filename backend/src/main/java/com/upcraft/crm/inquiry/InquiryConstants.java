package com.upcraft.crm.inquiry;

/**
 * The fixed names the inquiry module relies on: the kind of parent it registers with the engagement engine, the two
 * master lists it uses, the codes of the system statuses it sets itself, and the status categories its rules read. The
 * codes and categories are the ones the master-data migration seeds; the code never reads a label, which a workspace may
 * rename.
 */
public final class InquiryConstants {

    /** The kind of parent the engagement engine knows inquiries by. */
    public static final String PARENT_TYPE = "INQUIRY";

    /** The master list of inquiry statuses. */
    public static final String STATUS_LIST_CODE = "INQUIRY_STATUS";

    /** The master list of inquiry query types. */
    public static final String QUERY_TYPE_LIST_CODE = "INQUIRY_QUERY_TYPE";

    /** The system status every inquiry starts with. */
    public static final String STATUS_CODE_NEW = "NEW";

    /** The system status an inquiry gets when the first person is assigned. */
    public static final String STATUS_CODE_ASSIGNED = "ASSIGNED";

    /** The system status an inquiry gets when it is closed. */
    public static final String STATUS_CODE_CLOSED = "CLOSED";

    /** Category of a status that has not been picked up yet. */
    public static final String CATEGORY_OPEN = "OPEN";

    /** Category of a status that means someone is working on the inquiry; the only ones chosen by hand. */
    public static final String CATEGORY_ACTIVE = "ACTIVE";

    /** Category of the status an inquiry gets once it became a lead (set by the lead step, never here). */
    public static final String CATEGORY_CONVERTED = "CONVERTED";

    /** Category of a status that ends the inquiry. */
    public static final String CATEGORY_CLOSED = "CLOSED";

    private InquiryConstants() {
    }
}
