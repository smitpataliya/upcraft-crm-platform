package com.upcraft.crm.spike;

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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.upcraft.crm.spike.tenancy.TenantTaskRunner;

/**
 * Shared set-up for the isolation tests. Starts one real PostgreSQL container for the whole test
 * run, creates the two roles the design requires, and points the application at them:
 * Flyway connects as the owner role, the application connects as the non-owner runtime role.
 * The container's own user is a superuser, which bypasses Row-Level Security, so it is used only
 * to create fixtures and to read rows back; the application never uses it. Role passwords are
 * random per run and never written to a file or a log.
 */
@SpringBootTest
abstract class AbstractTenancySpikeTest {

    protected static final String MIGRATOR_ROLE_NAME = "app_migrator";
    protected static final String RUNTIME_ROLE_NAME = "app_runtime";

    private static final String POSTGRES_IMAGE_NAME = "postgres:16-alpine";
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
        // One connection, so tests can prove a pooled connection is reused across tenants.
        dynamicPropertyRegistry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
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
            throw new IllegalStateException("Could not create the spike database roles", roleCreationFailure);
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
     * Creates a tenant row as superuser.
     *
     * @param tenantName display name of the tenant
     * @return the new tenant's id
     */
    protected UUID createTenant(String tenantName) {
        UUID tenantIdentifier = UUID.randomUUID();
        executeSuperuserUpdate("insert into tenant (id, name) values (?, ?)", tenantIdentifier, tenantName);
        return tenantIdentifier;
    }

    /**
     * Inserts a note for a tenant as superuser, bypassing both isolation layers on purpose.
     *
     * @param tenantIdentifier owner of the note
     * @param noteTitle title to store
     * @return the new note's id
     */
    protected UUID insertNoteAsSuperuser(UUID tenantIdentifier, String noteTitle) {
        UUID noteIdentifier = UUID.randomUUID();
        executeSuperuserUpdate(
                "insert into spike_note (id, tenant_id, title) values (?, ?, ?)",
                noteIdentifier, tenantIdentifier, noteTitle);
        return noteIdentifier;
    }

    /**
     * Reads one text column of one note as superuser, to prove what is really stored.
     *
     * @param columnName column to read (a fixed name chosen by the test, never user input)
     * @param noteIdentifier note to read
     * @return the stored value, or null when the row does not exist
     */
    protected String readNoteColumnAsSuperuser(String columnName, UUID noteIdentifier) {
        String selectSql = String.format("select cast(%s as text) from spike_note where id = ?", columnName);
        try (Connection superuserConnection = openSuperuserConnection();
                PreparedStatement selectStatement = superuserConnection.prepareStatement(selectSql)) {
            selectStatement.setObject(1, noteIdentifier);
            try (ResultSet resultSet = selectStatement.executeQuery()) {
                return resultSet.next() ? resultSet.getString(1) : null;
            }
        } catch (SQLException readFailure) {
            throw new IllegalStateException("Superuser read-back failed", readFailure);
        }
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
