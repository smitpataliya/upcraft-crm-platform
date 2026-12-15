package com.upcraft.crm.iam.config;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * What the provisioning command is asked to do, given as {@code --crm.provision.*} arguments or
 * {@code CRM_PROVISION_*} environment variables. Used only while the {@code provision} profile is active.
 * Either create a business (name, buyer name, buyer email) or renew the invitation of a business whose
 * Admin has not accepted yet (reinvite-business); never both.
 *
 * @param businessName display name of the business to create
 * @param businessSlug optional address name; empty means it is made from the business name
 * @param buyerFullName display name of the buyer
 * @param buyerEmail email of the buyer, who becomes the Admin of the business
 * @param reinviteBusiness address name of an existing business whose pending Admin invitation is replaced
 *         with a new one (the old link stops working)
 */
@Validated
@ConfigurationProperties(prefix = "crm.provision")
public record ProvisioningProperties(
        @NotNull @DefaultValue("") String businessName,
        @NotNull @DefaultValue("") String businessSlug,
        @NotNull @DefaultValue("") String buyerFullName,
        @NotNull @DefaultValue("") String buyerEmail,
        @NotNull @DefaultValue("") String reinviteBusiness) {

    /**
     * Hides the buyer's email so it can never reach a log line by accident.
     *
     * @return a text form without the email
     */
    @Override
    public String toString() {
        return "ProvisioningProperties[businessName=" + businessName + ", businessSlug=" + businessSlug
                + ", reinviteBusiness=" + reinviteBusiness + "]";
    }
}
