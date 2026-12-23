package com.pintarapps.springforge.core.repository;

import com.pintarapps.springforge.core.entity.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class ProjectRepositoryTest {

    @Autowired
    private ProjectRepository projectRepository;

    private UUID ownerId;
    private UUID anotherOwnerId;

    @BeforeEach
    void setUp() {
        projectRepository.deleteAll();

        ownerId = UUID.randomUUID();
        anotherOwnerId = UUID.randomUUID();
    }

    @Test
    void save_shouldPersistProject() {
        Project project = new Project(ownerId, "SpringForge", "Test project");

        Project savedProject = projectRepository.saveAndFlush(project);

        assertThat(savedProject.getId()).isNotNull();
        assertThat(savedProject.getOwnerId()).isEqualTo(ownerId);
        assertThat(savedProject.getName()).isEqualTo("SpringForge");
        assertThat(savedProject.getDescription()).isEqualTo("Test project");
    }

    @Test
    void save_shouldGenerateUuid() {
        Project project = new Project(ownerId, "SpringForge", "Test project");
        Project savedProject = projectRepository.saveAndFlush(project);

        assertThat(savedProject.getId()).isNotNull();
    }

    @Test
    void save_shouldGenerateTimestamps() {
        Project project = new Project(ownerId, "SpringForge", "Test project");

        Project savedProject = projectRepository.saveAndFlush(project);

        assertThat(savedProject.getCreatedAt()).isNotNull();
        assertThat(savedProject.getUpdatedAt()).isNotNull();
    }

    @Test
    void findAllByOwnerId_shouldReturnOnlyProjectsOwnedByUser() {
        Project firstProject = new Project(ownerId, "Project 1", "Description 1");
        Project secondProject = new Project(ownerId, "Project 2", "Description 2");
        Project anotherUserProject = new Project(anotherOwnerId, "Another project", "Other description");

        projectRepository.saveAllAndFlush(List.of(firstProject, secondProject, anotherUserProject));

        List<Project> result = projectRepository.findAllByOwnerId(ownerId);

        assertThat(result).hasSize(2).extracting(Project::getName).containsExactlyInAnyOrder("Project 1", "Project 2");
    }

    @Test
    void findAllByOwnerId_shouldReturnEmptyListWhenNoProjectsExist() {
        List<Project> result = projectRepository.findAllByOwnerId(ownerId);

        assertThat(result).isEmpty();
    }

    @Test
    void findByIdAndOwnerId_shouldReturnProjectWhenBothMatch() {
        Project project = new Project(ownerId, "SpringForge", "Test project");
        Project savedProject = projectRepository.saveAndFlush(project);

        Optional<Project> result = projectRepository.findByIdAndOwnerId(savedProject.getId(), ownerId);

        assertThat(result).isPresent();
        assertThat(result.get().getName()).isEqualTo("SpringForge");
    }

    @Test
    void findByIdAndOwnerId_shouldReturnEmptyWhenOwnerDoesNotMatch() {
        Project project = new Project(ownerId, "SpringForge", "Test project");
        Project savedProject = projectRepository.saveAndFlush(project);

        Optional<Project> result = projectRepository.findByIdAndOwnerId(savedProject.getId(), anotherOwnerId);

        assertThat(result).isEmpty();
    }

    @Test
    void findByIdAndOwnerId_shouldReturnEmptyWhenProjectDoesNotExist() {
        Optional<Project> result = projectRepository.findByIdAndOwnerId(UUID.randomUUID(), ownerId);

        assertThat(result).isEmpty();
    }

    @Test
    void delete_shouldRemoveProject() {
        Project project = new Project(ownerId, "SpringForge", "Test project");

        Project savedProject = projectRepository.saveAndFlush(project);

        projectRepository.delete(savedProject);
        projectRepository.flush();

        assertThat(projectRepository.findById(savedProject.getId())).isEmpty();
    }
}
