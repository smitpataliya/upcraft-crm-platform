package com.upcraft.crm.probe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * S1 / AC-14: springdoc must run on Spring Boot 4.0.10 and describe the endpoint and its response
 * type in the OpenAPI document, because the TypeScript client is generated from that document.
 */
@SpringBootTest
class OpenApiDocsTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    // The generated OpenAPI document lists the probe path and the response DTO.
    @Test
    void apiDocs_whenRequested_describeProbeEndpointAndResponseType() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        String openApiDocument = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(openApiDocument).contains("/api/v1/probe").contains("ProbeResponseDTO");
    }

    // The probe endpoint itself answers with the message built through the module chain.
    @Test
    void probeEndpoint_whenCalled_returnsMessageFromAlphaModule() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        String responseBody = mockMvc.perform(get("/api/v1/probe"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(responseBody).contains("Hello probe from alpha");
    }
}
