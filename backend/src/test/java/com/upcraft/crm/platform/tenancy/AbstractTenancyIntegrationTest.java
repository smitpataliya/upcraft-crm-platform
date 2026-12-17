package com.upcraft.crm.platform.tenancy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Shared set-up for every integration test that touches the database (reusable isolation harness,
 * promoted from the Phase 0 spike). Starts one real PostgreSQL container for the whole test run,
 * creates the two roles the design requires, and points the application at them: Flyway connects
 * as the owner role, the application connects as the non-owner runtime role. The container's own
 * user is a superuser, which bypasses Row-Level Security, so it is used only to create fixtures and
 * to read rows back; the application never uses it. Role passwords are random per run and never
 * written to a file or a log. Needs Docker running.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class AbstractTenancyIntegrationTest {

    protected static final String MIGRATOR_ROLE_NAME = "app_migrator";
    protected static final String RUNTIME_ROLE_NAME = "app_runtime";

    private static final String POSTGRES_IMAGE_NAME = "postgres:16-alpine";
    private static final String MAXIMUM_POOL_SIZE_FOR_TESTS = "1";
    private static final PostgreSQLContainer POSTGRES_CONTAINER = new PostgreSQLContainer(POSTGRES_IMAGE_NAME);
    private static final String MIGRATOR_PASSWORD = UUID.randomUUID().toString();
    private static final String RUNTIME_PASSWORD = UUID.randomUUID().toString();

    static {
        POSTGRES_CONTAINER.start();
        createRolesAsSuperuser();
    }

    @Autowired
    protected TransactionTemplate transactionTemplate;

    @Autowired
    protected TenantTaskRunner tenantTaskRunner;

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    /**
     * Points Spring at the throwaway container: the application datasource uses the runtime role
     * and Flyway uses the owner role.
     *
     * @param dynamicPropertyRegistry registry that receives the connection settings
     */
    @DynamicPropertySource
    static void registerDatabaseProperties(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("spring.datasource.url", POSTGRES_CONTAINER::getJdbcUrl);
        dynamicPropertyRegistry.add("spring.datasource.username", () -> RUNTIME_ROLE_NAME);
        dynamicPropertyRegistry.add("spring.datasource.password", () -> RUNTIME_PASSWORD);
        dynamicPropertyRegistry.add("spring.flyway.url", POSTGRES_CONTAINER::getJdbcUrl);
        dynamicPropertyRegistry.add("spring.flyway.user", () -> MIGRATOR_ROLE_NAME);
        dynamicPropertyRegistry.add("spring.flyway.password", () -> MIGRATOR_PASSWORD);
        // Random signing secret per run (at least 32 characters), never written anywhere.
        dynamicPropertyRegistry.add("crm.security.jwt-secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
        // No session-validity cache in tests, so a revoked session is refused on the very next request.
        dynamicPropertyRegistry.add("crm.security.session-validity-cache-ttl", () -> "0s");
        // Same for page rights: a changed matrix is seen on the very next request (a dedicated test turns it on).
        dynamicPropertyRegistry.add("crm.security.access-cache-ttl", () -> "0s");
        // The start-up backfill of the master lists would add rows to the workspaces of other test classes; the
        // backfill tests call the service themselves.
        dynamicPropertyRegistry.add("crm.master.backfill-on-startup", () -> "false");
        // One connection, so tests can prove a pooled connection is reused across tenants.
        dynamicPropertyRegistry.add("spring.datasource.hikari.maximum-pool-size", () -> MAXIMUM_POOL_SIZE_FOR_TESTS);
    }

    /**
     * Creates the owner role and the non-owner runtime role as the container superuser, and hands
     * the public schema to the owner role so Flyway can create tables there.
     */
    private static void createRolesAsSuperuser() {
        try (Connection superuserConnection = openSuperuserConnection();
                Statement roleStatement = superuserConnection.createStatement()) {
            roleStatement.execute(String.format(
                    "CREATE ROLE %s LOGIN PASSWORD '%s' NOSUPERUSER NOBYPASSRLS",
                    MIGRATOR_ROLE_NAME, MIGRATOR_PASSWORD));
            roleStatement.execute(String.format(
                    "CREATE ROLE %s LOGIN PASSWORD '%s' NOSUPERUSER NOBYPASSRLS",
                    RUNTIME_ROLE_NAME, RUNTIME_PASSWORD));
            roleStatement.execute(String.format("ALTER SCHEMA public OWNER TO %s", MIGRATOR_ROLE_NAME));
            roleStatement.execute(String.format("GRANT USAGE ON SCHEMA public TO %s", RUNTIME_ROLE_NAME));
        } catch (SQLException roleCreationFailure) {
            throw new IllegalStateException("Could not create the test database roles", roleCreationFailure);
        }
    }

    /**
     * Opens a connection as the container superuser. Used only for fixtures and read-back checks.
     *
     * @return an open connection the caller must close
     * @throws SQLException when the container refuses the connection
     */
    protected static Connection openSuperuserConnection() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES_CONTAINER.getJdbcUrl(), POSTGRES_CONTAINER.getUsername(), POSTGRES_CONTAINER.getPassword());
    }

    /**
     * Runs an action in a transaction bound to the given tenant, the same way a request or job would.
     *
     * @param tenantIdentifier tenant to bind
     * @param tenantAction work to run inside the transaction
     * @param <ResultType> type the action returns
     * @return whatever the action returns
     */
    protected <ResultType> ResultType callAsTenant(UUID tenantIdentifier, Supplier<ResultType> tenantAction) {
        return tenantTaskRunner.callAs(tenantIdentifier,
                () -> transactionTemplate.execute(transactionStatus -> tenantAction.get()));
    }

    /**
     * Creates a business as superuser.
     *
     * @param tenantName display name; the slug is made unique from a random suffix
     * @return the new business id
     */
    protected UUID createTenantFixture(String tenantName) {
        UUID tenantId = UUID.randomUUID();
        executeSuperuserUpdate("insert into tenant (id, name, slug) values (?, ?, ?)",
                tenantId, tenantName, "t-" + tenantId.toString().substring(0, 13));
        return tenantId;
    }

    /**
     * Creates an active login account as superuser, hashing the password with the real encoder.
     *
     * @param email the account email (lower case)
     * @param rawPassword the password the test will log in with
     * @return the new account id
     */
    protected UUID createUserFixture(String email, String rawPassword) {
        return createUserFixtureWithHash(email, passwordEncoder.encode(rawPassword));
    }

    /**
     * Creates an active login account as superuser with a ready-made password hash (for example an
     * old bcrypt hash).
     *
     * @param email the account email (lower case)
     * @param passwordHash the encoded hash to store
     * @return the new account id
     */
    protected UUID createUserFixtureWithHash(String email, String passwordHash) {
        UUID userId = UUID.randomUUID();
        executeSuperuserUpdate(
                "insert into app_user (id, email, password_hash, full_name, account_status) values (?, ?, ?, ?, 'ACTIVE')",
                userId, email, passwordHash, "Test " + email);
        return userId;
    }

    /**
     * Reads one text value as superuser (read-back checks only).
     *
     * @param sql a query returning one row with one text column
     * @param parameters values bound in order
     * @return the value
     */
    protected String readSuperuserString(String sql, Object... parameters) {
        try (Connection superuserConnection = openSuperuserConnection();
                PreparedStatement queryStatement = superuserConnection.prepareStatement(sql)) {
            for (int parameterIndex = 0; parameterIndex < parameters.length; parameterIndex++) {
                queryStatement.setObject(parameterIndex + 1, parameters[parameterIndex]);
            }
            try (ResultSet resultSet = queryStatement.executeQuery()) {
                resultSet.next();
                return resultSet.getString(1);
            }
        } catch (SQLException readFailure) {
            throw new IllegalStateException("Superuser read-back statement failed", readFailure);
        }
    }

    /**
     * Links a user to a business as superuser with an ACTIVE membership holding the business's ADMIN role.
     *
     * @param tenantId the business
     * @param userId the account
     */
    protected void createMembershipFixture(UUID tenantId, UUID userId) {
        createMembershipFixtureWithStatus(tenantId, userId, "ACTIVE");
    }

    /**
     * Links a user to a business as superuser with the given membership status. The business's system
     * ADMIN role is created first when it does not exist yet, because every membership needs a role.
     *
     * @param tenantId the business
     * @param userId the account
     * @param membershipStatus INVITED, ACTIVE or DISABLED
     */
    protected void createMembershipFixtureWithStatus(UUID tenantId, UUID userId, String membershipStatus) {
        executeSuperuserUpdate(
                "insert into role (id, tenant_id, name, is_system) values (?, ?, 'ADMIN', true) on conflict do nothing",
                UUID.randomUUID(), tenantId);
        executeSuperuserUpdate("insert into tenant_membership (id, tenant_id, user_id, role_id, membership_status) "
                        + "values (?, ?, ?, (select id from role where tenant_id = ? and is_system), ?)",
                UUID.randomUUID(), tenantId, userId, tenantId, membershipStatus);
    }

    /**
     * Builds the command-line arguments that point a second, separately started application (the
     * provisioning command) at the same throwaway database, using the runtime role for the application
     * and the owner role for Flyway, exactly like the test context.
     *
     * @return the {@code --name=value} arguments, including a random signing secret
     */
    protected static String[] buildDatabaseCommandLineArguments() {
        return new String[] {
                "--spring.datasource.url=" + POSTGRES_CONTAINER.getJdbcUrl(),
                "--spring.datasource.username=" + RUNTIME_ROLE_NAME,
                "--spring.datasource.password=" + RUNTIME_PASSWORD,
                "--spring.flyway.url=" + POSTGRES_CONTAINER.getJdbcUrl(),
                "--spring.flyway.user=" + MIGRATOR_ROLE_NAME,
                "--spring.flyway.password=" + MIGRATOR_PASSWORD,
                "--crm.security.jwt-secret=" + UUID.randomUUID() + UUID.randomUUID()
        };
    }

    /**
     * Executes one parameterised statement as superuser (fixtures only).
     *
     * @param sql the statement
     * @param parameters values bound in order
     */
    protected void executeSuperuserUpdate(String sql, Object... parameters) {
        try (Connection superuserConnection = openSuperuserConnection();
                PreparedStatement updateStatement = superuserConnection.prepareStatement(sql)) {
            for (int parameterIndex = 0; parameterIndex < parameters.length; parameterIndex++) {
                updateStatement.setObject(parameterIndex + 1, parameters[parameterIndex]);
            }
            updateStatement.executeUpdate();
        } catch (SQLException fixtureFailure) {
            throw new IllegalStateException("Superuser fixture statement failed", fixtureFailure);
        }
    }
}
