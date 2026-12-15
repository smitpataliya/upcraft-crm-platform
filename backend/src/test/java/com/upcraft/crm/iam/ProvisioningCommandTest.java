package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.util.StringUtils;
import org.springframework.web.context.WebApplicationContext;

import com.upcraft.crm.CrmPlatformApplication;
import com.upcraft.crm.common.util.TokenHasher;
import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * P-11: the provisioning command is a second, separately started application (profile "provision"). It
 * creates the business, prints the link once, writes the token to no log, starts no web server, and a
 * refusal fails the start-up so the process would exit with a non-zero code.
 */
@ExtendWith(OutputCaptureExtension.class)
class ProvisioningCommandTest extends AbstractTenancyIntegrationTest {

    private static final String ACCEPT_URL = "http://localhost:3000/accept-invitation";
    private static final Pattern LINK_PATTERN = Pattern.compile(Pattern.quote(ACCEPT_URL) + "#token=([A-Za-z0-9_-]{43})");

    // The command creates the business and prints the working link exactly once, and keeps the token out of the logs.
    @Test
    void command_whenRun_createsBusinessPrintsLinkOnceAndStartsNoWebServer(CapturedOutput capturedOutput) {
        String businessName = "Command Co " + UUID.randomUUID().toString().substring(0, 8);
        String buyerEmail = "command-" + UUID.randomUUID() + "@example.test";

        try (ConfigurableApplicationContext commandContext = runCommand(businessName, buyerEmail)) {
            assertThat(commandContext).isNotInstanceOf(WebApplicationContext.class);
        }

        Matcher linkMatcher = LINK_PATTERN.matcher(capturedOutput.getAll());
        assertThat(linkMatcher.find()).as("the link is printed").isTrue();
        String printedToken = linkMatcher.group(1);
        assertThat(StringUtils.countOccurrencesOf(capturedOutput.getAll(), printedToken))
                .as("the token appears once in all output, so it is in no log line").isEqualTo(1);
        assertThat(capturedOutput.getAll()).doesNotContain(buyerEmail);
        assertThat(readSuperuserString("select count(*)::text from tenant where name = ?", businessName))
                .isEqualTo("1");
        assertThat(readSuperuserString("select count(*)::text from invitation where token_hash = ?",
                TokenHasher.sha256Hex(printedToken))).isEqualTo("1");
        assertThat(readSuperuserString("select account_status from app_user where lower(email) = ?", buyerEmail))
                .isEqualTo("INVITED");
    }

    // A refusal (email already registered) fails the start-up, names the code, and leaks no email.
    @Test
    void command_whenEmailAlreadyRegistered_failsWithTheCodeAndCreatesNothing(CapturedOutput capturedOutput) {
        String buyerEmail = "command-" + UUID.randomUUID() + "@example.test";
        try (ConfigurableApplicationContext firstContext = runCommand("First Command Co", buyerEmail)) {
            assertThat(firstContext).isNotNull();
        }
        String secondBusinessName = "Second Command Co " + UUID.randomUUID().toString().substring(0, 8);

        assertThatThrownBy(() -> runCommand(secondBusinessName, buyerEmail).close())
                .hasStackTraceContaining("EMAIL_ALREADY_REGISTERED");

        assertThat(readSuperuserString("select count(*)::text from tenant where name = ?", secondBusinessName))
                .isEqualTo("0");
        assertThat(capturedOutput.getAll()).doesNotContain(buyerEmail);
    }

    // Without the invitation page address the command refuses to run and creates nothing.
    @Test
    void command_whenInvitationUrlMissing_refusesToRun() {
        String businessName = "No Url Co " + UUID.randomUUID().toString().substring(0, 8);
        List<String> arguments = new ArrayList<>(List.of(buildDatabaseCommandLineArguments()));
        arguments.add("--crm.provision.business-name=" + businessName);
        arguments.add("--crm.provision.buyer-full-name=Command Buyer");
        arguments.add("--crm.provision.buyer-email=command-" + UUID.randomUUID() + "@example.test");

        assertThatThrownBy(() -> buildCommand().run(arguments.toArray(String[]::new)).close())
                .hasStackTraceContaining("CRM_INVITATION_ACCEPT_URL");

        assertThat(readSuperuserString("select count(*)::text from tenant where name = ?", businessName))
                .isEqualTo("0");
    }

    // Review finding 3: a link address that is not https (and not localhost) is refused before anything is created.
    @Test
    void command_whenInvitationUrlIsPlainHttpOnARealHost_refusesToRun() {
        String businessName = "Http Co " + UUID.randomUUID().toString().substring(0, 8);
        List<String> arguments = new ArrayList<>(List.of(buildDatabaseCommandLineArguments()));
        arguments.add("--crm.invitation.accept-url=http://app.example.com/accept-invitation");
        arguments.add("--crm.provision.business-name=" + businessName);
        arguments.add("--crm.provision.buyer-full-name=Command Buyer");
        arguments.add("--crm.provision.buyer-email=command-" + UUID.randomUUID() + "@example.test");

        assertThatThrownBy(() -> buildCommand().run(arguments.toArray(String[]::new)).close())
                .hasStackTraceContaining("must start with https://");

        assertThat(readSuperuserString("select count(*)::text from tenant where name = ?", businessName))
                .isEqualTo("0");
    }

    // Review finding 1: the command can renew a lost link, and the old link stops working.
    @Test
    void command_whenReinviteRequested_printsNewLinkAndRevokesTheOldOne(CapturedOutput capturedOutput) {
        String businessName = "Renew Co " + UUID.randomUUID().toString().substring(0, 8);
        try (ConfigurableApplicationContext firstContext = runCommand(businessName,
                "command-" + UUID.randomUUID() + "@example.test")) {
            assertThat(firstContext).isNotNull();
        }
        Matcher firstLinkMatcher = LINK_PATTERN.matcher(capturedOutput.getAll());
        assertThat(firstLinkMatcher.find()).isTrue();
        String firstToken = firstLinkMatcher.group(1);
        String businessSlug = readSuperuserString("select slug from tenant where name = ?", businessName);

        List<String> arguments = new ArrayList<>(List.of(buildDatabaseCommandLineArguments()));
        arguments.add("--crm.invitation.accept-url=" + ACCEPT_URL);
        arguments.add("--crm.provision.reinvite-business=" + businessSlug);
        try (ConfigurableApplicationContext renewContext = buildCommand().run(arguments.toArray(String[]::new))) {
            assertThat(renewContext).isNotNull();
        }

        Matcher allLinks = LINK_PATTERN.matcher(capturedOutput.getAll());
        String lastToken = null;
        while (allLinks.find()) {
            lastToken = allLinks.group(1);
        }
        assertThat(lastToken).isNotNull().isNotEqualTo(firstToken);
        assertThat(capturedOutput.getAll()).contains("Invitation renewed.");
        assertThat(readSuperuserString("select (revoked_at is not null)::text from invitation where token_hash = ?",
                TokenHasher.sha256Hex(firstToken))).isEqualTo("true");
        assertThat(readSuperuserString("select (revoked_at is null)::text from invitation where token_hash = ?",
                TokenHasher.sha256Hex(lastToken))).isEqualTo("true");
    }

    // Giving both a re-invite and business details is refused, not guessed at.
    @Test
    void command_whenReinviteAndCreationDetailsGiven_refusesToRun() {
        List<String> arguments = new ArrayList<>(List.of(buildDatabaseCommandLineArguments()));
        arguments.add("--crm.invitation.accept-url=" + ACCEPT_URL);
        arguments.add("--crm.provision.reinvite-business=some-business");
        arguments.add("--crm.provision.business-name=Another Co");

        assertThatThrownBy(() -> buildCommand().run(arguments.toArray(String[]::new)).close())
                .hasStackTraceContaining("not both");
    }

    /**
     * Starts the provisioning command the way an operator would: the "provision" profile and
     * {@code --crm.provision.*} arguments, against the throwaway database.
     */
    private ConfigurableApplicationContext runCommand(String businessName, String buyerEmail) {
        List<String> arguments = new ArrayList<>(List.of(buildDatabaseCommandLineArguments()));
        arguments.add("--crm.invitation.accept-url=" + ACCEPT_URL);
        arguments.add("--crm.provision.business-name=" + businessName);
        arguments.add("--crm.provision.buyer-full-name=Command Buyer");
        arguments.add("--crm.provision.buyer-email=" + buyerEmail);
        return buildCommand().run(arguments.toArray(String[]::new));
    }

    /**
     * Builds the second application with the "provision" profile switched on.
     */
    private SpringApplication buildCommand() {
        SpringApplication commandApplication = new SpringApplication(CrmPlatformApplication.class);
        commandApplication.setAdditionalProfiles("provision");
        return commandApplication;
    }
}
