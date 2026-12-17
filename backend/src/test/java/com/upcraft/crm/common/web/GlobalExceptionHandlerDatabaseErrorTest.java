package com.upcraft.crm.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Security review finding: the database's error text holds the values of the failing row, which for a contact are
 * personal data. A database failure must be logged by exception class and SQLState only, with no message and no
 * stack trace; any other unexpected failure keeps its stack trace.
 */
class GlobalExceptionHandlerDatabaseErrorTest {

    private static final String ROW_VALUES = "Failing row contains (Zebulon Quixote, "
            + "zebulon.quixote@privacy-check.example.test, +99 555 010 0199)";
    private static final String CHECK_VIOLATION_SQL_STATE = "23514";

    private final GlobalExceptionHandler globalExceptionHandler = new GlobalExceptionHandler();
    private final ListAppender<ILoggingEvent> capturedLogEvents = new ListAppender<>();
    private Logger handlerLogger;

    // Starts capturing what the handler logs.
    @BeforeEach
    void startCapturingLog() {
        handlerLogger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        capturedLogEvents.start();
        handlerLogger.addAppender(capturedLogEvents);
    }

    // Stops capturing so other tests are not affected.
    @AfterEach
    void stopCapturingLog() {
        handlerLogger.detachAppender(capturedLogEvents);
        capturedLogEvents.stop();
    }

    // A database failure whose text holds row values is logged by class and SQLState, with no message or stack.
    @Test
    void handleUnexpected_whenFailureComesFromTheDatabase_logsSqlStateAndNoRowValues() {
        SQLException databaseError = new SQLException("ERROR: new row violates a check constraint\n  Detail: "
                + ROW_VALUES, CHECK_VIOLATION_SQL_STATE);
        DataIntegrityViolationException wrappedError = new DataIntegrityViolationException(
                "could not execute statement " + ROW_VALUES, databaseError);

        ResponseEntity<Object> response = globalExceptionHandler.handleUnexpected(wrappedError);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(capturedLogEvents.list).hasSize(1);
        ILoggingEvent loggedEvent = capturedLogEvents.list.get(0);
        assertThat(loggedEvent.getFormattedMessage()).contains(CHECK_VIOLATION_SQL_STATE,
                "DataIntegrityViolationException").doesNotContain("Zebulon", "privacy-check", "555");
        assertThat(loggedEvent.getThrowableProxy()).isNull();
    }

    // Any other unexpected failure still logs its stack trace so it can be diagnosed.
    @Test
    void handleUnexpected_whenFailureIsNotFromTheDatabase_logsTheStackTrace() {
        ResponseEntity<Object> response = globalExceptionHandler.handleUnexpected(
                new IllegalStateException("something broke"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(capturedLogEvents.list).hasSize(1);
        assertThat(capturedLogEvents.list.get(0).getThrowableProxy()).isNotNull();
    }
}
