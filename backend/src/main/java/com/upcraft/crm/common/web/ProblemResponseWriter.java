package com.upcraft.crm.common.web;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import com.upcraft.crm.common.enums.ErrorCode;

/**
 * Writes an RFC 9457 problem+json body straight to the servlet response. Filters and the security
 * entry points run outside Spring MVC, so they cannot use the exception handler; this keeps their
 * error body identical to the one the handler produces (ADR-0010).
 */
@Component
@RequiredArgsConstructor
public class ProblemResponseWriter {

    private static final String PROBLEM_TYPE_ABOUT_BLANK = "about:blank";

    private final JsonMapper jsonMapper;

    /**
     * Writes the problem body with the status of the error code.
     *
     * @param response the response to write to
     * @param errorCode the stable code; its title and status are used
     * @throws IOException when the response cannot be written
     */
    public void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        Map<String, Object> problemBody = new LinkedHashMap<>();
        problemBody.put("type", PROBLEM_TYPE_ABOUT_BLANK);
        problemBody.put("title", errorCode.getTitle());
        problemBody.put("status", errorCode.getHttpStatus().value());
        problemBody.put("code", errorCode.name());
        problemBody.put("traceId", MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY));
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(jsonMapper.writeValueAsString(problemBody));
    }
}
