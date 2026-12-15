package com.upcraft.crm.iam.service;

import com.upcraft.crm.iam.model.ProvisionBusinessRequest;
import com.upcraft.crm.iam.model.ProvisionedBusiness;

/**
 * Creates a sold business together with its Admin (docs/10-roles-and-access.md rule 1). Today it is
 * called by the provisioning command; a platform endpoint can call it later without any change here.
 */
public interface ProvisioningService {

    /**
     * Creates, in one transaction, the business, its system ADMIN role, the buyer's INVITED account and
     * membership, and a single-use invitation.
     *
     * @param provisionBusinessRequest the business and the buyer
     * @return the ids and the invitation token (the only copy; it is not stored)
     * @throws jakarta.validation.ConstraintViolationException when the input is invalid
     * @throws com.upcraft.crm.common.exception.ConflictException when the email already has an account
     *         or the business address is taken; nothing is created
     */
    ProvisionedBusiness provisionBusiness(ProvisionBusinessRequest provisionBusinessRequest);

    /**
     * Replaces the pending invitation of a business whose Admin has not accepted yet (the link was lost or
     * expired): every open invitation of that Admin is revoked and one new single-use invitation is issued.
     *
     * @param businessSlug the address name of the business
     * @return the ids and the new invitation token (the only copy; it is not stored)
     * @throws com.upcraft.crm.common.exception.ConflictException when the business does not exist or has no
     *         Admin waiting to accept (or more than one); nothing is changed
     */
    ProvisionedBusiness reinviteBuyer(String businessSlug);
}
