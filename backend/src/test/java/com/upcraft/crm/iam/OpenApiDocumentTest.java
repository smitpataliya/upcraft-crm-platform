package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import com.upcraft.crm.iam.support.AbstractAccessIntegrationTest;

/**
 * Frontend plan step S0: the API description (OpenAPI) is produced by the real application, lists every endpoint the
 * frontend uses, and is written to {@code target/openapi/openapi.json}, from where it is copied to the frontend's
 * committed snapshot. Switched on only for this class: in production the description stays off, and when it is on it
 * still needs a signed-in caller.
 */
@TestPropertySource(properties = "springdoc.api-docs.enabled=true")
class OpenApiDocumentTest extends AbstractAccessIntegrationTest {

    private static final String API_DOCS_URL = "/v3/api-docs";
    private static final String TEST_PROBE_PATH_PART = "/test-probe";
    private static final Path SNAPSHOT_PATH = Path.of("target", "openapi", "openapi.json");

    private static final List<String> EXPECTED_OPERATIONS = List.of(
            "post /api/v1/auth/login", "post /api/v1/auth/refresh", "post /api/v1/auth/select-tenant",
            "post /api/v1/auth/logout", "post /api/v1/auth/accept-invitation",
            "post /api/v1/auth/accept-invitation/signed-in", "get /api/v1/me", "get /api/v1/me/access",
            "get /api/v1/pages", "get /api/v1/members", "post /api/v1/members",
            "patch /api/v1/members/{membershipId}", "post /api/v1/members/{membershipId}/resend-invite",
            "delete /api/v1/members/{membershipId}/invitation", "get /api/v1/roles", "post /api/v1/roles",
            "get /api/v1/roles/{roleId}", "patch /api/v1/roles/{roleId}", "delete /api/v1/roles/{roleId}",
            "post /api/v1/roles/{roleId}/clone", "put /api/v1/roles/{roleId}/access",
            "get /api/v1/businesses", "post /api/v1/businesses", "get /api/v1/businesses/{businessId}",
            "patch /api/v1/businesses/{businessId}", "delete /api/v1/businesses/{businessId}",
            "get /api/v1/businesses/{businessId}/summary", "post /api/v1/businesses/{businessId}/deactivate",
            "post /api/v1/businesses/{businessId}/activate", "get /api/v1/businesses/{businessId}/contacts",
            "get /api/v1/contacts", "post /api/v1/contacts", "get /api/v1/contacts/{contactId}",
            "patch /api/v1/contacts/{contactId}", "delete /api/v1/contacts/{contactId}");

    // The description needs a sign-in, lists every operation the frontend uses, and is saved for the frontend.
    @Test
    void apiDocs_whenSwitchedOn_listsEveryFrontendOperationAndIsSaved() throws Exception {
        String adminEmail = uniqueEmail();
        createBusinessWithAdmin("Open Api Ltd", adminEmail);

        int withoutToken = mockMvc.perform(get(API_DOCS_URL)).andReturn().getResponse().getStatus();
        MvcResult docsResult = mockMvc.perform(get(API_DOCS_URL)
                .header(HttpHeaders.AUTHORIZATION, signIn(adminEmail))).andReturn();

        assertThat(withoutToken).isEqualTo(401);
        assertThat(docsResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode apiDocument = JSON_MAPPER.readTree(docsResult.getResponse().getContentAsString());
        List<String> documentedOperations = new ArrayList<>();
        apiDocument.get("paths").propertyNames().forEach(path -> apiDocument.get("paths").get(path)
                .propertyNames().forEach(method -> documentedOperations.add(method + " " + path)));
        assertThat(documentedOperations).containsAll(EXPECTED_OPERATIONS);
        JsonNode schemaNode = apiDocument.get("components").get("schemas");
        List<String> memberRequiredNames = new ArrayList<>();
        schemaNode.get("MemberResponseDTO").get("required").forEach(name -> memberRequiredNames.add(name.asString()));
        assertThat(memberRequiredNames).contains("email", "roleId", "status", "version")
                .doesNotContain("fullName", "invitationExpiresAt", "lastLoginAt");
        JsonNode sessionTenantNode = schemaNode.get("AuthSessionResponseDTO").get("properties").get("tenant");
        assertThat(sessionTenantNode.has("oneOf")).isTrue();
        assertThat(sessionTenantNode.has("$ref")).isFalse();
        schemaNode.propertyNames().forEach(schemaName -> {
            JsonNode propertyNodes = schemaNode.get(schemaName).get("properties");
            if (propertyNodes != null) {
                propertyNodes.propertyNames().forEach(propertyName -> assertThat(
                        propertyNodes.get(propertyName).has("$ref")
                                && propertyNodes.get(propertyName).has("type"))
                        .as("%s.%s must not have both a type and a $ref", schemaName, propertyName).isFalse());
            }
        });
        // The test-only probe controller (src/test) is in the running test application but is not part of the API.
        ObjectNode pathsNode = (ObjectNode) apiDocument.get("paths");
        pathsNode.propertyNames().stream().filter(path -> path.contains(TEST_PROBE_PATH_PART)).toList()
                .forEach(pathsNode::remove);
        Files.createDirectories(SNAPSHOT_PATH.getParent());
        Files.writeString(SNAPSHOT_PATH, JSON_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(apiDocument)
                + System.lineSeparator(), StandardCharsets.UTF_8);
    }
}
