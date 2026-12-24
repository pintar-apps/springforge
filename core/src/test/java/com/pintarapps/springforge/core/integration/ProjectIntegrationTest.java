package com.pintarapps.springforge.core.integration;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "security.jwt.issuer=springforge-auth",
        "security.jwt.audience=springforge-api",
        "security.jwt.jwk-set-uri=http://localhost:18089/.well-known/jwks.json"
})
@AutoConfigureMockMvc
@Transactional
class ProjectIntegrationTest {

    private static final String BASE_URL = "/api/v1/core/projects";
    private static final String OWNER_A = "11111111-1111-1111-1111-111111111111";
    private static final String OWNER_B = "22222222-2222-2222-2222-222222222222";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Complete project lifecycle works through the application")
    void projectLifecycleWorks() throws Exception {

        MvcResult createResult = mockMvc.perform(post(BASE_URL).with(asUser(OWNER_A)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Integration project",
                                    "description": "Created by integration test."
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Integration project"))
                .andExpect(jsonPath("$.description").value("Created by integration test."))
                .andReturn();

        JsonNode createdProject = objectMapper.readTree(createResult.getResponse().getContentAsString());

        String projectId = createdProject.get("id").asString();

        mockMvc.perform(get(BASE_URL + "/" + projectId).with(asUser(OWNER_A)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(projectId))
                .andExpect(jsonPath("$.name").value("Integration project"));

        mockMvc.perform(put(BASE_URL + "/" + projectId).with(asUser(OWNER_A)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Updated integration project",
                                    "description": "Updated description."
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated integration project"))
                .andExpect(jsonPath("$.description").value("Updated description."));

        mockMvc.perform(get(BASE_URL + "/" + projectId).with(asUser(OWNER_A))).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated integration project"));

        mockMvc.perform(delete(BASE_URL + "/" + projectId).with(asUser(OWNER_A))).andExpect(status().isNoContent());
        mockMvc.perform(get(BASE_URL + "/" + projectId).with(asUser(OWNER_A))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Users can only see their own projects")
    void usersCanOnlySeeTheirOwnProjects() throws Exception {
        mockMvc.perform(post(BASE_URL).with(asUser(OWNER_A)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Owner A project",
                                    "description": "Private project."
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get(BASE_URL).with(asUser(OWNER_B))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(BASE_URL).with(asUser(OWNER_A))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Owner A project"));
    }

    @Test
    @DisplayName("Users cannot access another user's project")
    void usersCannotAccessAnotherUsersProject() throws Exception {
        MvcResult result = mockMvc.perform(post(BASE_URL).with(asUser(OWNER_A)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Private project",
                                    "description": "Owned by another user."
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String projectId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(get(BASE_URL + "/" + projectId).with(asUser(OWNER_B))).andExpect(status().isNotFound());
        mockMvc.perform(put(BASE_URL + "/" + projectId).with(asUser(OWNER_B)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Unauthorized update",
                                    "description": "Must not be saved."
                                }
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete(BASE_URL + "/" + projectId).with(asUser(OWNER_B))).andExpect(status().isNotFound());
        mockMvc.perform(get(BASE_URL + "/" + projectId).with(asUser(OWNER_A))).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Private project"));
    }

    private @NonNull RequestPostProcessor asUser(String userId) {
        return jwt().jwt(jwt -> jwt.subject(userId)
                .claim("username", "integration-user")
                .claim("email", "integration@example.com")
                .claim("roles", List.of("USER"))
        );
    }
}
