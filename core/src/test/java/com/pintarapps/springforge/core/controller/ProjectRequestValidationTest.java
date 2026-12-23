package com.pintarapps.springforge.core.controller;

import com.pintarapps.springforge.core.service.ProjectService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProjectController.class)
@AutoConfigureMockMvc(addFilters = false)
class ProjectRequestValidationTest {

    private static final String PROJECTS_URL = "/api/v1/core/projects";
    private static final String PROJECT_ID = "550e8400-e29b-41d4-a716-446655440000";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    @Test
    @DisplayName("Rejects project creation with missing name")
    void rejectsCreationWithMissingName() throws Exception {
        performPost("""
                {
                    "description": "Test description"
                }
                """);
    }

    @Test
    @DisplayName("Rejects project creation with blank name")
    void rejectsCreationWithBlankName() throws Exception {
        performPost("""
                {
                    "name": "   ",
                    "description": "Test description"
                }
                """);
    }

    @Test
    @DisplayName("Rejects project creation with name exceeding 100 characters")
    void rejectsCreationWithNameExceedingLimit() throws Exception {
        String name = "a".repeat(101);
        performPost("""
                {
                    "name": "%s",
                    "description": "Test description"
                }
                """.formatted(name));
    }

    @Test
    @DisplayName("Rejects project creation with description exceeding 500 characters")
    void rejectsCreationWithDescriptionExceedingLimit() throws Exception {
        String description = "a".repeat(501);
        performPost("""
                {
                    "name": "Test project",
                    "description": "%s"
                }
                """.formatted(description));
    }

    @Test
    @DisplayName("Rejects project update with blank name")
    void rejectsUpdateWithBlankName() throws Exception {
        performPut("""
                {
                    "name": " ",
                    "description": "Test description"
                }
                """);
    }

    @Test
    @DisplayName("Rejects project update with name exceeding 100 characters")
    void rejectsUpdateWithNameExceedingLimit() throws Exception {
        String name = "a".repeat(101);
        performPut("""
                {
                    "name": "%s",
                    "description": "Test description"
                }
                """.formatted(name));
    }

    @Test
    @DisplayName("Rejects project update with description exceeding 500 characters")
    void rejectsUpdateWithDescriptionExceedingLimit() throws Exception {
        String description = "a".repeat(501);
        performPut("""
                {
                    "name": "Test project",
                    "description": "%s"
                }
                """.formatted(description));
    }

    private void performPost(String json) throws Exception {
        mockMvc.perform(post(PROJECTS_URL).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }

    private void performPut(String json) throws Exception {
        mockMvc.perform(put(PROJECTS_URL + "/" + PROJECT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }
}
