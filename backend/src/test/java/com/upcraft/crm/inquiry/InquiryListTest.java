package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-2: the list filters by status, status group, text, assignee and date range; shows only the workspace's own
 * inquiries; refuses a sort field that is not on the allow-list and a page size over 100.
 */
class InquiryListTest extends AbstractInquiryIntegrationTest {

    private static final int MAXIMUM_PAGE_SIZE = 100;

    // Filtering by one status item and by a status group returns only the matching inquiries.
    @Test
    void listInquiries_filteredByStatusAndCategory_returnsOnlyMatchingInquiries() throws Exception {
        Workspace workspace = createSeededWorkspace("List Status Workspace");
        JsonNode firstInquiry = newInquiry(workspace);
        newInquiry(workspace);
        assignInquiry(workspace.adminBearer(), idOf(firstInquiry), newMemberUserId(workspace.tenantId()));
        UUID assignedStatusId = itemIdOf(workspace.tenantId(), STATUS_LIST, "ASSIGNED");

        assertThat(numbersOf(listWith(workspace, "status", assignedStatusId.toString())))
                .containsExactly("INQ-000001");
        assertThat(numbersOf(listWith(workspace, "category", "OPEN"))).containsExactly("INQ-000002");
        assertThat(numbersOf(listWith(workspace, "category", "ACTIVE"))).containsExactly("INQ-000001");
        assertThat(numbersOf(listWith(workspace, "category", "CLOSED"))).isEmpty();
        assertThat(numbersOf(listWith(workspace, "category", "NO_SUCH_GROUP"))).isEmpty();
    }

    // The search text matches name, subject and company anywhere, and number and email only from the start.
    @Test
    void listInquiries_withSearchText_matchesNameSubjectCompanyAndPrefixOfNumberAndEmail() throws Exception {
        Workspace workspace = createSeededWorkspace("List Search Workspace");
        Map<String, Object> firstFields = inquiryFields(workspace.tenantId());
        firstFields.put("requesterName", "Alice Verma");
        firstFields.put("requesterEmail", "zz.contact@example.test");
        firstFields.put("subject", "Warehouse scanners");
        firstFields.put("companyName", "Northwind Traders");
        createInquiry(workspace.adminBearer(), firstFields);
        Map<String, Object> secondFields = inquiryFields(workspace.tenantId());
        secondFields.put("requesterName", "Bob Rao");
        createInquiry(workspace.adminBearer(), secondFields);

        assertThat(numbersOf(listWith(workspace, "q", "verma"))).containsExactly("INQ-000001");
        assertThat(numbersOf(listWith(workspace, "q", "SCANNERS"))).containsExactly("INQ-000001");
        assertThat(numbersOf(listWith(workspace, "q", "wind trad"))).containsExactly("INQ-000001");
        assertThat(numbersOf(listWith(workspace, "q", "zz.contact"))).containsExactly("INQ-000001");
        assertThat(numbersOf(listWith(workspace, "q", "contact@"))).isEmpty();
        assertThat(numbersOf(listWith(workspace, "q", "inq-000002"))).containsExactly("INQ-000002");
        assertThat(numbersOf(listWith(workspace, "q", "000002"))).isEmpty();
        // Characters that mean something to the database's like are matched as plain text.
        assertThat(numbersOf(listWith(workspace, "q", "%"))).isEmpty();
        assertThat(numbersOf(listWith(workspace, "q", "_"))).isEmpty();
    }

    // The assignee filter returns the inquiries that person is assigned to, and not those of a removed assignment.
    @Test
    void listInquiries_filteredByAssignee_returnsOnlyInquiriesOfThatPerson() throws Exception {
        Workspace workspace = createSeededWorkspace("List Assignee Workspace");
        JsonNode firstInquiry = newInquiry(workspace);
        JsonNode secondInquiry = newInquiry(workspace);
        UUID firstPerson = newMemberUserId(workspace.tenantId());
        UUID secondPerson = newMemberUserId(workspace.tenantId());
        assignInquiry(workspace.adminBearer(), idOf(firstInquiry), firstPerson);
        assignInquiry(workspace.adminBearer(), idOf(secondInquiry), secondPerson);
        assignInquiry(workspace.adminBearer(), idOf(secondInquiry), firstPerson);

        assertThat(numbersOf(listWith(workspace, "assigneeId", firstPerson.toString())))
                .containsExactlyInAnyOrder("INQ-000001", "INQ-000002");
        assertThat(numbersOf(listWith(workspace, "assigneeId", secondPerson.toString())))
                .containsExactly("INQ-000002");
        assertThat(numbersOf(listWith(workspace, "assigneeId", UUID.randomUUID().toString()))).isEmpty();

        JsonNode assignments = readBody(send(getRequest(inquiryUrl(idOf(secondInquiry), "assignments")),
                workspace.adminBearer(), null).andExpect(status().isOk()).andReturn());
        String assignmentOfFirstPerson = null;
        for (JsonNode assignment : assignments) {
            if (firstPerson.toString().equals(assignment.get("assigneeUserId").asString())) {
                assignmentOfFirstPerson = assignment.get("id").asString();
            }
        }
        send(deleteRequest(inquiryUrl(idOf(secondInquiry), "assignments") + "/" + assignmentOfFirstPerson),
                workspace.adminBearer(), null).andExpect(status().isNoContent());

        assertThat(numbersOf(listWith(workspace, "assigneeId", firstPerson.toString())))
                .containsExactly("INQ-000001");
    }

    // The date range keeps the inquiries created at or after "from" and before "to".
    @Test
    void listInquiries_filteredByDateRange_returnsOnlyInquiriesInsideIt() throws Exception {
        Workspace workspace = createSeededWorkspace("List Date Workspace");
        newInquiry(workspace);
        Instant anHourAgo = Instant.now().minus(Duration.ofHours(1));
        Instant inAnHour = Instant.now().plus(Duration.ofHours(1));

        assertThat(numbersOf(listWith(workspace, "from", anHourAgo.toString()))).hasSize(1);
        assertThat(numbersOf(listWith(workspace, "from", inAnHour.toString()))).isEmpty();
        assertThat(numbersOf(listWith(workspace, "to", inAnHour.toString()))).hasSize(1);
        assertThat(numbersOf(listWith(workspace, "to", anHourAgo.toString()))).isEmpty();
    }

    // The newest inquiry comes first by default; the sort can be changed on the allow-list.
    @Test
    void listInquiries_sorted_followsTheChosenAllowedFieldAndDirection() throws Exception {
        Workspace workspace = createSeededWorkspace("List Sort Workspace");
        for (String requesterName : List.of("Charlie", "Alice", "Bob")) {
            Map<String, Object> fields = inquiryFields(workspace.tenantId());
            fields.put("requesterName", requesterName);
            createInquiry(workspace.adminBearer(), fields);
        }

        assertThat(numbersOf(listWith(workspace, "q", ""))).containsExactly("INQ-000003", "INQ-000002", "INQ-000001");
        assertThat(requesterNamesOf(sortedBy(workspace, "requesterName", "ASC")))
                .containsExactly("Alice", "Bob", "Charlie");
        assertThat(numbersOf(sortedBy(workspace, "number", "ASC")))
                .containsExactly("INQ-000001", "INQ-000002", "INQ-000003");
    }

    // A sort field outside the allow-list and a page size over 100 are refused.
    @Test
    void listInquiries_withUnknownSortFieldOrOversizedPage_answers400() throws Exception {
        Workspace workspace = createSeededWorkspace("List Refusal Workspace");

        send(getRequest(INQUIRIES_URL).param("sortBy", "status"), workspace.adminBearer(), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        send(getRequest(INQUIRIES_URL).param("sortBy", "requesterEmail; drop table inquiry"),
                workspace.adminBearer(), null).andExpect(status().isBadRequest());
        send(getRequest(INQUIRIES_URL).param("size", String.valueOf(MAXIMUM_PAGE_SIZE + 1)),
                workspace.adminBearer(), null).andExpect(status().isBadRequest());
        send(getRequest(INQUIRIES_URL).param("size", String.valueOf(MAXIMUM_PAGE_SIZE)), workspace.adminBearer(),
                null).andExpect(status().isOk());
    }

    // Paging reports the total and never repeats or skips a row at a page boundary.
    @Test
    void listInquiries_paged_reportsTotalAndKeepsEveryRowOnceAcrossPages() throws Exception {
        Workspace workspace = createSeededWorkspace("List Paging Workspace");
        for (int inquiryCount = 0; inquiryCount < 5; inquiryCount++) {
            newInquiry(workspace);
        }
        List<String> seenNumbers = new ArrayList<>();

        for (int pageNumber = 0; pageNumber < 3; pageNumber++) {
            JsonNode page = readBody(send(getRequest(INQUIRIES_URL).param("size", "2")
                    .param("page", String.valueOf(pageNumber)), workspace.adminBearer(), null)
                    .andExpect(status().isOk()).andReturn());
            assertThat(page.get("totalElements").asLong()).isEqualTo(5);
            seenNumbers.addAll(numbersOf(page));
        }

        assertThat(seenNumbers).containsExactly("INQ-000005", "INQ-000004", "INQ-000003", "INQ-000002", "INQ-000001");
    }

    // An inquiry of another workspace never shows up, whatever the filter.
    @Test
    void listInquiries_withTwoWorkspaces_neverShowsTheOtherWorkspacesInquiries() throws Exception {
        Workspace firstWorkspace = createSeededWorkspace("List Isolation One");
        Workspace secondWorkspace = createSeededWorkspace("List Isolation Two");
        newInquiry(firstWorkspace);

        JsonNode secondList = readBody(send(getRequest(INQUIRIES_URL), secondWorkspace.adminBearer(), null)
                .andExpect(status().isOk()).andReturn());

        assertThat(secondList.get("content")).isEmpty();
        assertThat(secondList.get("totalElements").asLong()).isZero();
    }

    /**
     * Reads the list with one filter set.
     */
    private JsonNode listWith(Workspace workspace, String parameterName, String parameterValue) throws Exception {
        MockHttpServletRequestBuilder request = getRequest(INQUIRIES_URL).param(parameterName, parameterValue);
        return readBody(send(request, workspace.adminBearer(), null).andExpect(status().isOk()).andReturn());
    }

    /**
     * Reads the list with a sort field and direction.
     */
    private JsonNode sortedBy(Workspace workspace, String sortField, String sortDirection) throws Exception {
        MockHttpServletRequestBuilder request = getRequest(INQUIRIES_URL).param("sortBy", sortField)
                .param("sortDirection", sortDirection);
        return readBody(send(request, workspace.adminBearer(), null).andExpect(status().isOk()).andReturn());
    }

    /**
     * Collects the inquiry numbers of a page, in the order shown.
     */
    private List<String> numbersOf(JsonNode page) {
        List<String> numbers = new ArrayList<>();
        page.get("content").forEach(inquiry -> numbers.add(inquiry.get("number").asString()));
        return numbers;
    }

    /**
     * Collects the requester names of a page, in the order shown.
     */
    private List<String> requesterNamesOf(JsonNode page) {
        List<String> names = new ArrayList<>();
        page.get("content").forEach(inquiry -> names.add(inquiry.get("requesterName").asString()));
        return names;
    }
}
