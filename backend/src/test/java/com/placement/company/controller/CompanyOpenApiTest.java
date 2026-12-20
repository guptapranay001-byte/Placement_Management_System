package com.placement.company.controller;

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
class CompanyOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void listCompaniesAndUnprofiledUsers_exposeExpandedPageableQueryParametersWithoutStringStub() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode openApi = objectMapper.readTree(result.getResponse().getContentAsString());

        for (String path : new String[]{"/api/v1/companies", "/api/v1/companies/unprofiled-users"}) {
            JsonNode parameters = openApi.path("paths").path(path).path("get").path("parameters");
            assertThat(parameters.isArray()).isTrue();

            Map<String, JsonNode> paramsByName = new HashMap<>();
            for (JsonNode param : parameters) {
                paramsByName.put(param.path("name").asText(), param);
            }

            assertThat(paramsByName).doesNotContainKey("pageable");
            assertThat(paramsByName).containsKeys("search", "page", "size", "sort");

            for (String name : new String[]{"page", "size", "sort"}) {
                assertThat(paramsByName.get(name).path("in").asText()).isEqualTo("query");
            }

            JsonNode sortParam = paramsByName.get("sort");
            assertThat(sortParam.toString()).doesNotContain("[\"string\"]");
            assertThat(sortParam.path("example").asText("")).doesNotContain("string");
            assertThat(sortParam.path("schema").path("default").toString()).doesNotContain("string");
        }
    }
}
