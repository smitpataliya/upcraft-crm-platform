package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.StringUtils;

import com.upcraft.crm.CrmPlatformApplication;
import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * The provisioning command started the way an operator starts it: a separate JVM running the application's
 * {@code main} method. {@link ProvisioningCommandTest} runs the command in-process and closes the context itself,
 * so it cannot see a thread that keeps the process alive after the link is printed (a non-daemon scheduler
 * thread once did, see ADR-0011). Here the process must end by itself, with exit code 0 on success and a
 * non-zero code on a refusal.
 */
class ProvisioningCommandProcessTest extends AbstractTenancyIntegrationTest {

    private static final String ACCEPT_URL = "http://localhost:3000/accept-invitation";
    private static final Pattern LINK_PATTERN = Pattern.compile(Pattern.quote(ACCEPT_URL) + "#token=([A-Za-z0-9_-]{43})");
    private static final Duration PROCESS_DEADLINE = Duration.ofSeconds(120);

    // The process prints the link once and ends with exit code 0 on its own, without being killed.
    @Test
    void command_whenStartedAsProcess_endsByItselfWithExitCodeZero(@TempDir Path outputDirectory) throws Exception {
        String businessName = "Process Co " + UUID.randomUUID().toString().substring(0, 8);
        String buyerEmail = "process-" + UUID.randomUUID() + "@example.test";

        CommandResult commandResult = runCommandAsProcess(outputDirectory, businessName, buyerEmail);

        assertThat(commandResult.endedOnItsOwn()).as("the process ended without being killed").isTrue();
        assertThat(commandResult.exitCode()).isZero();
        Matcher linkMatcher = LINK_PATTERN.matcher(commandResult.output());
        assertThat(linkMatcher.find()).as("the link is printed").isTrue();
        assertThat(StringUtils.countOccurrencesOf(commandResult.output(), linkMatcher.group(1)))
                .as("the token appears once in all output").isEqualTo(1);
        assertThat(readSuperuserString("select count(*)::text from tenant where name = ?", businessName))
                .isEqualTo("1");
    }

    // A refusal ends the process by itself too, with a non-zero exit code and no link.
    @Test
    void command_whenRefusedAsProcess_endsByItselfWithNonZeroExitCode(@TempDir Path outputDirectory) throws Exception {
        String buyerEmail = "process-" + UUID.randomUUID() + "@example.test";
        CommandResult firstResult = runCommandAsProcess(outputDirectory, "Process First Co", buyerEmail);
        assertThat(firstResult.exitCode()).isZero();

        CommandResult secondResult = runCommandAsProcess(outputDirectory, "Process Second Co", buyerEmail);

        assertThat(secondResult.endedOnItsOwn()).as("the process ended without being killed").isTrue();
        assertThat(secondResult.exitCode()).isNotZero();
        assertThat(secondResult.output()).contains("EMAIL_ALREADY_REGISTERED");
        assertThat(LINK_PATTERN.matcher(secondResult.output()).find()).as("no link on a refusal").isFalse();
    }

    /**
     * Starts the application's main class in a child JVM with the "provision" profile against the throwaway
     * database, waits for it to end, and kills it if it does not end in time.
     */
    private CommandResult runCommandAsProcess(Path outputDirectory, String businessName, String buyerEmail)
            throws IOException, InterruptedException {
        List<String> commandLine = new ArrayList<>();
        commandLine.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        commandLine.add("-cp");
        commandLine.add(System.getProperty("java.class.path"));
        commandLine.add(CrmPlatformApplication.class.getName());
        commandLine.add("--spring.profiles.active=provision");
        commandLine.addAll(List.of(buildDatabaseCommandLineArguments()));
        commandLine.add("--crm.invitation.accept-url=" + ACCEPT_URL);
        commandLine.add("--crm.provision.business-name=" + businessName);
        commandLine.add("--crm.provision.buyer-full-name=Process Buyer");
        commandLine.add("--crm.provision.buyer-email=" + buyerEmail);

        Path outputFile = Files.createTempFile(outputDirectory, "command-", ".log");
        Process commandProcess = new ProcessBuilder(commandLine)
                .redirectErrorStream(true)
                .redirectOutput(outputFile.toFile())
                .start();
        boolean endedOnItsOwn = commandProcess.waitFor(PROCESS_DEADLINE.toSeconds(), TimeUnit.SECONDS);
        if (!endedOnItsOwn) {
            commandProcess.destroyForcibly().waitFor();
        }
        return new CommandResult(endedOnItsOwn, commandProcess.exitValue(),
                Files.readString(outputFile, StandardCharsets.UTF_8));
    }

    private record CommandResult(boolean endedOnItsOwn, int exitCode, String output) {
    }
}
