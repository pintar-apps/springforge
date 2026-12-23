package com.pintarapps.springforge.core.service;

import com.pintarapps.springforge.core.entity.Project;
import com.pintarapps.springforge.core.model.request.CreateProjectRequest;
import com.pintarapps.springforge.core.model.request.UpdateProjectRequest;
import com.pintarapps.springforge.core.model.response.ProjectResponse;
import com.pintarapps.springforge.core.repository.ProjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @InjectMocks
    private ProjectService projectService;

    private UUID ownerId;
    private UUID projectId;
    private Project project;

    @BeforeEach
    void setUp() {
        ownerId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        project = new Project(ownerId, "SpringForge", "Test project");
    }

    @Test
    void getAll_shouldReturnOnlyProjectsOwnedByUser() {
        Project secondProject = new Project(ownerId, "Another project", "Description");
        when(projectRepository.findAllByOwnerId(ownerId)).thenReturn(List.of(project, secondProject));
        List<ProjectResponse> result = projectService.getAll(ownerId);


        assertThat(result).hasSize(2);
        assertThat(result)
                .extracting(ProjectResponse::name)
                .containsExactly("SpringForge", "Another project");

        verify(projectRepository).findAllByOwnerId(ownerId);
    }

    @Test
    void getAll_shouldReturnEmptyListWhenUserHasNoProjects() {
        when(projectRepository.findAllByOwnerId(ownerId)).thenReturn(List.of());
        List<ProjectResponse> result = projectService.getAll(ownerId);

        assertThat(result).isEmpty();
        verify(projectRepository).findAllByOwnerId(ownerId);
    }

    @Test
    void getById_shouldReturnProjectWhenItBelongsToUser() {
        when(projectRepository.findByIdAndOwnerId(projectId, ownerId)).thenReturn(Optional.of(project));

        ProjectResponse result = projectService.getById(projectId, ownerId);

        assertThat(result.name()).isEqualTo("SpringForge");
        assertThat(result.description()).isEqualTo("Test project");
        verify(projectRepository).findByIdAndOwnerId(projectId, ownerId);
    }

    @Test
    void getById_shouldThrowNotFoundWhenProjectDoesNotExist() {
        when(projectRepository.findByIdAndOwnerId(projectId, ownerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.getById(projectId, ownerId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");

        verify(projectRepository).findByIdAndOwnerId(projectId, ownerId);
    }

    @Test
    void getById_shouldNotReturnProjectOwnedByAnotherUser() {
        UUID anotherUserId = UUID.randomUUID();

        when(projectRepository.findByIdAndOwnerId(projectId, anotherUserId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.getById(projectId, anotherUserId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");
        verify(projectRepository).findByIdAndOwnerId(projectId, anotherUserId);
    }

    @Test
    void create_shouldSaveAndReturnProject() {
        CreateProjectRequest request = new CreateProjectRequest("SpringForge", "Test project");

        when(projectRepository.saveAndFlush(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ProjectResponse result = projectService.create(ownerId, request);

        assertThat(result.name()).isEqualTo("SpringForge");
        assertThat(result.description()).isEqualTo("Test project");

        verify(projectRepository).saveAndFlush(argThat(savedProject -> savedProject.getOwnerId().equals(ownerId)
                && savedProject.getName().equals("SpringForge")
                && savedProject.getDescription().equals("Test project")
        ));
    }

    @Test
    void update_shouldUpdateProjectWhenItBelongsToUser() {
        UpdateProjectRequest request = new UpdateProjectRequest("Updated project", "Updated description");

        when(projectRepository.findByIdAndOwnerId(projectId, ownerId)).thenReturn(Optional.of(project));
        when(projectRepository.saveAndFlush(project)).thenReturn(project);
        ProjectResponse result = projectService.update(projectId, ownerId, request);

        assertThat(result.name()).isEqualTo("Updated project");
        assertThat(result.description()).isEqualTo("Updated description");

        verify(projectRepository).findByIdAndOwnerId(projectId, ownerId);
        verify(projectRepository).saveAndFlush(project);
    }

    @Test
    void update_shouldThrowNotFoundWhenProjectDoesNotExist() {
        UpdateProjectRequest request = new UpdateProjectRequest("Updated project", "Updated description");

        when(projectRepository.findByIdAndOwnerId(projectId, ownerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.update(projectId, ownerId, request))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");

        verify(projectRepository, never()).saveAndFlush(any(Project.class));
    }

    @Test
    void delete_shouldDeleteProjectWhenItBelongsToUser() {
        when(projectRepository.findByIdAndOwnerId(projectId, ownerId)).thenReturn(Optional.of(project));
        projectService.delete(projectId, ownerId);

        verify(projectRepository).findByIdAndOwnerId(projectId, ownerId);
        verify(projectRepository).delete(project);
    }

    @Test
    void delete_shouldThrowNotFoundWhenProjectDoesNotExist() {
        when(projectRepository.findByIdAndOwnerId(projectId, ownerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.delete(projectId, ownerId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");

        verify(projectRepository, never()).delete(any(Project.class));
    }
}
