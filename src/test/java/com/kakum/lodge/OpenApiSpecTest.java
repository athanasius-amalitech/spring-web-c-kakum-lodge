package com.kakum.lodge;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Keeps the published contract honest: if behaviour changes, the spec must change with it.
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiSpecTest {

    private static final String API_ERROR_REF = "#/components/schemas/ApiError";
    private static final String BOOK_A_CABIN = "$.paths['/api/cabins/{cabinId}/bookings'].post";

    @Autowired
    private MockMvc mockMvc;

    private ResultActions spec() throws Exception {
        return mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void theRetrySafeBookingListsEveryOutcome() throws Exception {
        ResultActions spec = spec()
                .andExpect(jsonPath(BOOK_A_CABIN + ".responses.length()").value(5));
        for (String code : List.of("201", "400", "404", "409", "422")) {
            spec.andExpect(jsonPath(BOOK_A_CABIN + ".responses['" + code + "']").exists());
        }
    }

    @Test
    void theRetrySafeBookingRequiresTheIdempotencyKeyHeader() throws Exception {
        spec()
                .andExpect(jsonPath(BOOK_A_CABIN + ".parameters[?(@.name == 'Idempotency-Key')].in")
                        .value("header"))
                .andExpect(jsonPath(BOOK_A_CABIN
                        + ".parameters[?(@.name == 'Idempotency-Key')].required").value(true));
    }

    @Test
    void thePatchEndpointIsDocumentedWithBothJsonMediaTypes() throws Exception {
        String patch = "$.paths['/api/bookings/{id}'].patch";
        spec()
                .andExpect(jsonPath(patch + ".requestBody.content['application/json']").exists())
                .andExpect(jsonPath(patch + ".requestBody.content['application/merge-patch+json']")
                        .exists())
                .andExpect(jsonPath(patch + ".responses['409']").exists());
    }

    @Test
    void createsAreDocumentedAs201AndDeletesAs204() throws Exception {
        spec()
                .andExpect(jsonPath("$.paths['/api/bookings'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/bookings'].post.responses['200']")
                        .doesNotExist())
                .andExpect(jsonPath("$.paths['/api/bookings/{id}'].delete.responses['204']")
                        .exists());
    }

    @Test
    void everyErrorResponseUsesTheApiErrorBody() throws Exception {
        String body = spec().andReturn().getResponse().getContentAsString();
        JsonNode paths = JsonMapper.builder().build().readTree(body).get("paths");

        List<String> errorRefs = new ArrayList<>();
        paths.forEach(path -> path.forEach(operation -> operation.get("responses").properties()
                .stream()
                .filter(response -> response.getKey().startsWith("4"))
                .forEach(response -> errorRefs.add(response.getValue()
                        .at("/content/application~1json/schema/$ref").asString()))));

        assertThat(errorRefs).isNotEmpty().allMatch(API_ERROR_REF::equals);
    }

    @Test
    void theTwoKindsOfNightAreSeparateSchemas() throws Exception {
        spec()
                .andExpect(jsonPath("$.components.schemas.PricedNight").exists())
                .andExpect(jsonPath("$.components.schemas.CalendarNight").exists());
    }
}
