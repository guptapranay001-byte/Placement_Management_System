package com.placement.student.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest(properties = {
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=false"
})
@AutoConfigureMockMvc
class StudentOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void listStudents_exposesExpandedPageableQueryParametersWithoutStringStub() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode openApi = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode parameters = openApi.path("paths")
                .path("/api/v1/students")
                .path("get")
                .path("parameters");

        assertThat(parameters.isArray()).isTrue();

        Map<String, JsonNode> paramsByName = new HashMap<>();
        for (JsonNode param : parameters) {
            paramsByName.put(param.path("name").asText(), param);
        }

        assertThat(paramsByName).doesNotContainKey("pageable");
        assertThat(paramsByName).containsKeys("branch", "page", "size", "sort");

        for (String name : new String[]{"page", "size", "sort"}) {
            assertThat(paramsByName.get(name).path("in").asText()).isEqualTo("query");
        }

        JsonNode sortParam = paramsByName.get("sort");
        assertThat(sortParam.toString()).doesNotContain("[\"string\"]");
        assertThat(sortParam.path("example").asText("")).doesNotContain("string");
        assertThat(sortParam.path("schema").path("default").toString()).doesNotContain("string");

        JsonNode unprofiledParams = openApi.path("paths")
                .path("/api/v1/students/unprofiled-users")
                .path("get")
                .path("parameters");
        assertThat(unprofiledParams.isArray()).isTrue();
        Map<String, JsonNode> unprofiledByName = new HashMap<>();
        for (JsonNode param : unprofiledParams) {
            unprofiledByName.put(param.path("name").asText(), param);
        }
        assertThat(unprofiledByName).doesNotContainKey("pageable");
        assertThat(unprofiledByName).containsKeys("branch", "search", "page", "size", "sort");
        assertThat(unprofiledByName.get("sort").toString()).doesNotContain("[\"string\"]");
    }
}
