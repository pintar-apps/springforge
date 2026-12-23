package com.pintarapps.springforge.core.controller;

import com.pintarapps.springforge.core.service.ProjectService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProjectController.class)
class ProjectValidationTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID PROJECT_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    @Test
    @DisplayName("Rejects project creation with missing name")
    void rejectsCreationWithMissingName() throws Exception {
        mockMvc.perform(post("/api/v1/core/projects").with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "description": "Test description"
                                }
                                """)).andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("Rejects project creation with blank name")
    void rejectsCreationWithBlankName() throws Exception {
        mockMvc.perform(post("/api/v1/core/projects").with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "   ",
                                    "description": "Test description"
                                }
                                """)).andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("Rejects project creation with name exceeding 100 characters")
    void rejectsCreationWithLongName() throws Exception {
        String name = "A".repeat(101);
        mockMvc.perform(post("/api/v1/core/projects").with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "%s",
                                    "description": "Test description"
                                }
                                """.formatted(name))).andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("Rejects project creation with description exceeding 500 characters")
    void rejectsCreationWithLongDescription() throws Exception {
        String description = "A".repeat(501);
        mockMvc.perform(post("/api/v1/core/projects").with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Test project",
                                    "description": "%s"
                                }
                                """.formatted(description))).andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("Rejects project update with blank name")
    void rejectsUpdateWithBlankName() throws Exception {
        mockMvc.perform(put("/api/v1/core/projects/{id}", PROJECT_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "",
                                    "description": "Updated description"
                                }
                                """)).andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("Rejects project update with name exceeding 100 characters")
    void rejectsUpdateWithLongName() throws Exception {
        String name = "A".repeat(101);

        mockMvc.perform(put("/api/v1/core/projects/{id}", PROJECT_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "%s",
                                    "description": "Updated description"
                                }
                                """.formatted(name))).andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("Rejects project update with description exceeding 500 characters")
    void rejectsUpdateWithLongDescription() throws Exception {
        String description = "A".repeat(501);

        mockMvc.perform(put("/api/v1/core/projects/{id}", PROJECT_ID)
                        .with(jwt().jwt(jwt -> jwt.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Updated project",
                                    "description": "%s"
                                }
                                """.formatted(description))).andExpect(status().isBadRequest());

        verifyNoInteractions(projectService);
    }
}
