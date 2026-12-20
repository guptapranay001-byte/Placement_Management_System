package com.placement.admin.controller;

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
class AdminUserOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void listAdminUsers_exposesExpandedPageableQueryParametersWithoutStringStub() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode openApi = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode parameters = openApi.path("paths")
                .path("/api/v1/admin/users")
                .path("get")
                .path("parameters");

        assertThat(parameters.isArray()).isTrue();

        Map<String, JsonNode> paramsByName = new HashMap<>();
        for (JsonNode param : parameters) {
            paramsByName.put(param.path("name").asText(), param);
        }

        assertThat(paramsByName).doesNotContainKey("pageable");
        assertThat(paramsByName).containsKeys("page", "size", "sort");

        for (String name : new String[]{"page", "size", "sort"}) {
            assertThat(paramsByName.get(name).path("in").asText()).isEqualTo("query");
        }

        JsonNode sortParam = paramsByName.get("sort");
        String sortJson = sortParam.toString();
        assertThat(sortJson).doesNotContain("[\"string\"]");
        assertThat(sortParam.path("example").asText("")).doesNotContain("string");
        assertThat(sortParam.path("schema").path("default").toString()).doesNotContain("string");
    }
}
