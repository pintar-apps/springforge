package com.pintarapps.springforge.core.controller;

import com.pintarapps.springforge.core.model.request.CreateProjectRequest;
import com.pintarapps.springforge.core.model.request.UpdateProjectRequest;
import com.pintarapps.springforge.core.model.response.ProjectResponse;
import com.pintarapps.springforge.core.security.config.SecurityConfig;
import com.pintarapps.springforge.core.security.handler.JsonAccessDeniedHandler;
import com.pintarapps.springforge.core.security.handler.JsonAuthenticationEntryPoint;
import com.pintarapps.springforge.core.service.ProjectService;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProjectController.class)
@Import({
        SecurityConfig.class,
        JsonAuthenticationEntryPoint.class,
        JsonAccessDeniedHandler.class
})
class ProjectControllerTest {

    private static final String BASE_URL = "/api/v1/core/projects";
    private static final UUID OWNER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID PROJECT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-01-02T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    @Contract(" -> new")
    private @NonNull ProjectResponse projectResponse() {
        return new ProjectResponse(PROJECT_ID, "SpringForge", "Test project", CREATED_AT, UPDATED_AT);
    }

    @Test
    @DisplayName("GET /projects returns all projects")
    void getAllReturnsProjects() throws Exception {
        when(projectService.getAll(OWNER_ID)).thenReturn(List.of(projectResponse()));

        mockMvc.perform(get(BASE_URL).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(PROJECT_ID.toString()))
                .andExpect(jsonPath("$[0].name").value("SpringForge"))
                .andExpect(jsonPath("$[0].description").value("Test project"))
                .andExpect(jsonPath("$[0].createdAt").value(CREATED_AT.toString()))
                .andExpect(jsonPath("$[0].updatedAt").value(UPDATED_AT.toString()));

        verify(projectService).getAll(OWNER_ID);
    }

    @Test
    @DisplayName("GET /projects returns empty list")
    void getAllReturnsEmptyList() throws Exception {
        when(projectService.getAll(OWNER_ID)).thenReturn(List.of());

        mockMvc.perform(get(BASE_URL).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(projectService).getAll(OWNER_ID);
    }

    @Test
    @DisplayName("GET /projects/{id} returns project")
    void getByIdReturnsProject() throws Exception {
        when(projectService.getById(PROJECT_ID, OWNER_ID)).thenReturn(projectResponse());

        mockMvc.perform(get(BASE_URL + "/" + PROJECT_ID).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(PROJECT_ID.toString()))
                .andExpect(jsonPath("$.name").value("SpringForge"));

        verify(projectService).getById(PROJECT_ID, OWNER_ID);
    }

    @Test
    @DisplayName("GET /projects/{id} returns 404 when project does not exist")
    void getByIdReturnsNotFound() throws Exception {
        when(projectService.getById(PROJECT_ID, OWNER_ID)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found."));

        mockMvc.perform(get(BASE_URL + "/" + PROJECT_ID).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        verify(projectService).getById(PROJECT_ID, OWNER_ID);
    }

    @Test
    @DisplayName("POST /projects creates project")
    void createProjectReturnsCreated() throws Exception {
        when(projectService.create(eq(OWNER_ID), any(CreateProjectRequest.class))).thenReturn(projectResponse());

        mockMvc.perform(post(BASE_URL).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "SpringForge",
                                    "description": "Test project"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(PROJECT_ID.toString()))
                .andExpect(jsonPath("$.name").value("SpringForge"))
                .andExpect(jsonPath("$.description").value("Test project"));

        verify(projectService).create(eq(OWNER_ID), any(CreateProjectRequest.class));
    }

    @Test
    @DisplayName("POST /projects returns 400 when name is blank")
    void createProjectRejectsBlankName() throws Exception {
        mockMvc.perform(post(BASE_URL).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": " ",
                                    "description": "Test project"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.fieldErrors.name").value("must not be blank"));

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("POST /projects returns 400 when name exceeds 100 characters")
    void createProjectRejectsLongName() throws Exception {
        String longName = "a".repeat(101);

        mockMvc.perform(post(BASE_URL).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "%s",
                                    "description": "Test project"
                                }
                                """.formatted(longName)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.name").exists());

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("PUT /projects/{id} updates project")
    void updateProjectReturnsUpdatedProject() throws Exception {
        when(projectService.update(eq(PROJECT_ID), eq(OWNER_ID), any(UpdateProjectRequest.class))).thenReturn(projectResponse());

        mockMvc.perform(put(BASE_URL + "/" + PROJECT_ID).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "SpringForge",
                                    "description": "Updated description"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(PROJECT_ID.toString()))
                .andExpect(jsonPath("$.name").value("SpringForge"));

        verify(projectService).update(eq(PROJECT_ID), eq(OWNER_ID), any(UpdateProjectRequest.class));
    }

    @Test
    @DisplayName("PUT /projects/{id} rejects blank name")
    void updateProjectRejectsBlankName() throws Exception {
        mockMvc.perform(put(BASE_URL + "/" + PROJECT_ID).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "",
                                    "description": "Updated description"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.name").exists());

        verifyNoInteractions(projectService);
    }

    @Test
    @DisplayName("DELETE /projects/{id} deletes project")
    void deleteProjectReturnsNoContent() throws Exception {
        doNothing().when(projectService).delete(PROJECT_ID, OWNER_ID);

        mockMvc.perform(delete(BASE_URL + "/" + PROJECT_ID).with(jwt().jwt(jwt -> jwt.subject(OWNER_ID.toString()))))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(projectService).delete(PROJECT_ID, OWNER_ID);
    }

    @Test
    @DisplayName("Unauthenticated request returns 401")
    void unauthenticatedRequestReturnsUnauthorized() throws Exception {
        mockMvc.perform(get(BASE_URL)).andExpect(status().isUnauthorized());

        verifyNoInteractions(projectService);
    }
}
