package com.upcraft.crm.iam.provisioning;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.ConstraintViolationException;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.iam.config.CrmInvitationProperties;
import com.upcraft.crm.iam.config.ProvisioningProperties;
import com.upcraft.crm.iam.model.ProvisionBusinessRequest;
import com.upcraft.crm.iam.model.ProvisionedBusiness;
import com.upcraft.crm.iam.service.ProvisioningService;

/**
 * The provisioning command (ADR-0011). Runs only under the {@code provision} profile, which also turns the
 * web server off, so one run does one job and ends: either create a business and its Admin, or (with
 * {@code crm.provision.reinvite-business}) replace the lost or expired invitation of a business whose Admin
 * has not accepted yet. It prints the invitation link once to standard output and never writes the token to
 * a log. A refusal (invalid input, email or address taken, nothing to re-invite, missing or insecure link
 * setting) fails the start-up, so the process exits with a non-zero code. Run it from an interactive
 * terminal: under a service manager or container, the platform's log collector would keep the printed link.
 */
@Component
@Profile("provision")
@RequiredArgsConstructor
public class ProvisioningCommandRunner implements ApplicationRunner {

    private static final String ACCEPT_TOKEN_SEPARATOR = "#token=";
    private static final String VIOLATION_SEPARATOR = "; ";
    private static final String HTTPS_SCHEME = "https";
    private static final String HTTP_SCHEME = "http";
    private static final Set<String> LOCAL_DEVELOPMENT_HOSTS = Set.of("localhost", "127.0.0.1");

    private final ProvisioningService provisioningService;
    private final ProvisioningProperties provisioningProperties;
    private final CrmInvitationProperties crmInvitationProperties;

    /**
     * Creates the business, or renews its invitation, from the {@code crm.provision.*} settings and prints
     * the invitation link.
     *
     * @param applicationArguments the command line (not used; inputs come from the bound settings)
     */
    @Override
    public void run(ApplicationArguments applicationArguments) {
        assertAcceptUrlIsUsable(crmInvitationProperties.acceptUrl());
        boolean renewingInvitation = !provisioningProperties.reinviteBusiness().isBlank();
        if (renewingInvitation) {
            assertNoCreationInputsGiven();
            ProvisionedBusiness renewedBusiness = reinviteWithClearRefusal(provisioningProperties.reinviteBusiness());
            printInvitation("Invitation renewed. The old link no longer works.", renewedBusiness);
            return;
        }
        String requestedSlug = provisioningProperties.businessSlug().isBlank()
                ? null
                : provisioningProperties.businessSlug().trim();
        ProvisionBusinessRequest provisionBusinessRequest = new ProvisionBusinessRequest(
                provisioningProperties.businessName(), requestedSlug,
                provisioningProperties.buyerFullName(), provisioningProperties.buyerEmail());
        ProvisionedBusiness provisionedBusiness = provisionWithClearRefusal(provisionBusinessRequest);
        printInvitation("Business created.", provisionedBusiness);
    }

    /**
     * Refuses a missing link address, and any address that would send the token over the network in clear
     * text: only https is accepted, plain http only for localhost and 127.0.0.1 (local development).
     */
    private void assertAcceptUrlIsUsable(String acceptUrl) {
        if (acceptUrl.isBlank()) {
            throw new IllegalStateException(
                    "Provisioning refused: set CRM_INVITATION_ACCEPT_URL to the page where buyers set a password");
        }
        URI parsedAddress;
        try {
            parsedAddress = new URI(acceptUrl);
        } catch (URISyntaxException malformedAddress) {
            throw new IllegalStateException("Provisioning refused: CRM_INVITATION_ACCEPT_URL is not a valid address");
        }
        String scheme = parsedAddress.getScheme() == null ? "" : parsedAddress.getScheme().toLowerCase(Locale.ROOT);
        String host = parsedAddress.getHost() == null ? "" : parsedAddress.getHost().toLowerCase(Locale.ROOT);
        boolean secureAddress = HTTPS_SCHEME.equals(scheme) && !host.isEmpty();
        boolean localDevelopmentAddress = HTTP_SCHEME.equals(scheme) && LOCAL_DEVELOPMENT_HOSTS.contains(host);
        if (!secureAddress && !localDevelopmentAddress) {
            throw new IllegalStateException(
                    "Provisioning refused: CRM_INVITATION_ACCEPT_URL must start with https:// (http:// only for localhost)");
        }
    }

    /**
     * Renewing an invitation and creating a business are different jobs; giving both is a typing mistake
     * that must not be guessed at.
     */
    private void assertNoCreationInputsGiven() {
        boolean anyCreationInputGiven = !provisioningProperties.businessName().isBlank()
                || !provisioningProperties.businessSlug().isBlank()
                || !provisioningProperties.buyerFullName().isBlank()
                || !provisioningProperties.buyerEmail().isBlank();
        if (anyCreationInputGiven) {
            throw new IllegalStateException(
                    "Provisioning refused: give either reinvite-business or the business and buyer details, not both");
        }
    }

    /**
     * Calls the service and turns its refusals into one short message without the buyer's personal data.
     */
    private ProvisionedBusiness provisionWithClearRefusal(ProvisionBusinessRequest provisionBusinessRequest) {
        try {
            return provisioningService.provisionBusiness(provisionBusinessRequest);
        } catch (ConstraintViolationException invalidInput) {
            String problems = invalidInput.getConstraintViolations().stream()
                    .map(violation -> violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining(VIOLATION_SEPARATOR));
            throw new IllegalStateException("Provisioning refused: " + problems);
        } catch (ConflictException clash) {
            throw new IllegalStateException("Provisioning refused: " + clash.getErrorCode().name());
        }
    }

    /**
     * Calls the re-invite and turns its refusal into one short message.
     */
    private ProvisionedBusiness reinviteWithClearRefusal(String businessSlug) {
        try {
            return provisioningService.reinviteBuyer(businessSlug);
        } catch (ConflictException clash) {
            throw new IllegalStateException("Provisioning refused: " + clash.getErrorCode().name());
        }
    }

    /**
     * Prints the one copy of the link to standard output (the operator's terminal), nowhere else.
     */
    private void printInvitation(String headline, ProvisionedBusiness provisionedBusiness) {
        String invitationLink = crmInvitationProperties.acceptUrl() + ACCEPT_TOKEN_SEPARATOR
                + provisionedBusiness.invitationToken();
        System.out.println(headline + " tenantId=" + provisionedBusiness.tenantId());
        System.out.println("Send this link to the buyer privately. It is shown only once and works until "
                + provisionedBusiness.invitationExpiresAt() + ":");
        System.out.println(invitationLink);
    }
}
