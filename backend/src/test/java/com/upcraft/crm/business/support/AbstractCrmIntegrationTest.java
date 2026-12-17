package com.upcraft.crm.business.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.iam.support.AbstractAccessIntegrationTest;

/**
 * Helpers for the business and contact tests: a workspace with an Admin, members with chosen page rights, and short
 * calls to the endpoints with a real sign-in, so every test goes through the real access check and database.
 */
public abstract class AbstractCrmIntegrationTest extends AbstractAccessIntegrationTest {

    protected static final String BUSINESSES_URL = "/api/v1/businesses";
    protected static final String CONTACTS_URL = "/api/v1/contacts";
    private static final long PARALLEL_REQUEST_TIMEOUT_SECONDS = 60;

    /**
     * A workspace and its Admin's sign-in.
     *
     * @param tenantId the workspace
     * @param adminBearer the Authorization header value of the Admin
     */
    protected record Workspace(UUID tenantId, String adminBearer) {
    }

    /**
     * One page right for a member's role.
     *
     * @param pageCode the page
     * @param read the read right
     * @param write the write right
     */
    protected record PageGrant(String pageCode, boolean read, boolean write) {
    }

    /**
     * Shorthand for a page right.
     *
     * @param pageCode the page
     * @param read the read right
     * @param write the write right
     * @return the right
     */
    protected static PageGrant grant(String pageCode, boolean read, boolean write) {
        return new PageGrant(pageCode, read, write);
    }

    /**
     * Creates a workspace with one active Admin and signs the Admin in.
     *
     * @param workspaceName the workspace name
     * @return the workspace
     * @throws Exception when the sign-in fails
     */
    protected Workspace createWorkspace(String workspaceName) throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin(workspaceName, adminEmail);
        return new Workspace(tenantId, signIn(adminEmail));
    }

    /**
     * Creates a member with a role that holds exactly the given page rights and signs the member in.
     *
     * @param tenantId the workspace
     * @param grants the page rights of the role
     * @return the Authorization header value of the member
     * @throws Exception when the sign-in fails
     */
    protected String memberBearer(UUID tenantId, PageGrant... grants) throws Exception {
        UUID roleId = createRoleFixture(tenantId, "Role " + UUID.randomUUID());
        for (PageGrant pageGrant : grants) {
            grantFixture(tenantId, roleId, pageGrant.pageCode(), pageGrant.read(), pageGrant.write());
        }
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);
        return signIn(memberEmail);
    }

    /**
     * Builds the JSON body of a business with a name and the given extra fields.
     *
     * @param name the business name
     * @return the fields as a map the test may extend
     */
    protected Map<String, Object> businessFields(String name) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("name", name);
        return fields;
    }

    /**
     * Builds the JSON body of a contact with the required fields.
     *
     * @param businessId the business, or null to leave it out
     * @param fullName the contact name
     * @return the fields as a map the test may extend
     */
    protected Map<String, Object> contactFields(UUID businessId, String fullName) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (businessId != null) {
            fields.put("businessId", businessId.toString());
        }
        fields.put("fullName", fullName);
        fields.put("title", "Head of Operations");
        fields.put("responsibility", "Buys the software");
        return fields;
    }

    /**
     * Converts a map to a JSON text.
     *
     * @param body the fields
     * @return the JSON text
     */
    protected String json(Map<String, Object> body) {
        return JSON_MAPPER.writeValueAsString(body);
    }

    /**
     * Sends a request with a JSON body and the bearer token.
     *
     * @param requestBuilder the request
     * @param bearer the Authorization header value
     * @param body the JSON text, or null for none
     * @return the result to assert on
     * @throws Exception when the request fails
     */
    protected ResultActions send(MockHttpServletRequestBuilder requestBuilder, String bearer, String body)
            throws Exception {
        requestBuilder.header(HttpHeaders.AUTHORIZATION, bearer);
        if (body != null) {
            requestBuilder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(requestBuilder);
    }

    /**
     * Creates a business through the endpoint and returns the answer.
     *
     * @param bearer the Authorization header value of a member who may write businesses
     * @param businessName the name
     * @return the created business as JSON
     * @throws Exception when the request fails
     */
    protected JsonNode createBusiness(String bearer, String businessName) throws Exception {
        MvcResult result = send(post(BUSINESSES_URL), bearer, json(businessFields(businessName))).andReturn();
        return readBody(result);
    }

    /**
     * Creates a contact through the endpoint and returns the answer.
     *
     * @param bearer the Authorization header value of a member who may write contacts
     * @param businessId the business
     * @param fullName the contact name
     * @return the created contact as JSON
     * @throws Exception when the request fails
     */
    protected JsonNode createContact(String bearer, UUID businessId, String fullName) throws Exception {
        MvcResult result = send(post(CONTACTS_URL), bearer, json(contactFields(businessId, fullName))).andReturn();
        return readBody(result);
    }

    /**
     * Reads the JSON body of an answer.
     *
     * @param result the answer
     * @return the body
     * @throws Exception when the body cannot be read
     */
    protected JsonNode readBody(MvcResult result) throws Exception {
        return JSON_MAPPER.readTree(result.getResponse().getContentAsString());
    }

    /**
     * Reads the id of a created record.
     *
     * @param createdRecord the answer of a create call
     * @return the id
     */
    protected UUID idOf(JsonNode createdRecord) {
        return UUID.fromString(createdRecord.get("id").asString());
    }

    /**
     * Shorthand for a GET request to a path.
     *
     * @param path the path
     * @return the request
     */
    protected MockHttpServletRequestBuilder getRequest(String path) {
        return get(path);
    }

    /**
     * Shorthand for a PATCH request to a path.
     *
     * @param path the path
     * @return the request
     */
    protected MockHttpServletRequestBuilder patchRequest(String path) {
        return patch(path);
    }

    /**
     * Shorthand for a DELETE request to a path.
     *
     * @param path the path
     * @return the request
     */
    protected MockHttpServletRequestBuilder deleteRequest(String path) {
        return delete(path);
    }

    /**
     * Sends a request and returns only the HTTP status, for tests that run several requests at the same time.
     *
     * @param requestBuilder the request
     * @param bearer the Authorization header value
     * @param body the JSON text, or null for none
     * @return the HTTP status of the answer
     * @throws Exception when the request fails
     */
    protected int statusOf(MockHttpServletRequestBuilder requestBuilder, String bearer, String body)
            throws Exception {
        return send(requestBuilder, bearer, body).andReturn().getResponse().getStatus();
    }

    /**
     * Runs the given requests on separate threads that are released at the same moment, and returns their HTTP
     * statuses in the order of the requests. Used to prove that two parallel requests cannot both win a race.
     *
     * @param requests what each thread does; each returns an HTTP status
     * @return the statuses, in the order of the requests
     * @throws Exception when a request fails or a thread does not finish within the time limit
     */
    protected List<Integer> runInParallel(List<Callable<Integer>> requests) throws Exception {
        CountDownLatch startSignal = new CountDownLatch(1);
        ExecutorService parallelExecutor = Executors.newFixedThreadPool(requests.size());
        try {
            List<Future<Integer>> pendingStatuses = new ArrayList<>();
            for (Callable<Integer> request : requests) {
                pendingStatuses.add(parallelExecutor.submit(() -> {
                    startSignal.await();
                    return request.call();
                }));
            }
            startSignal.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> pendingStatus : pendingStatuses) {
                statuses.add(pendingStatus.get(PARALLEL_REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            parallelExecutor.shutdownNow();
        }
    }
}
