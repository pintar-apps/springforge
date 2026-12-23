package com.pintarapps.springforge.core.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class ProjectEntityTest {

    @Autowired
    private TestEntityManager entityManager;

    @Test
    @DisplayName("Generates UUID when project is persisted")
    void generatesUuidWhenPersisted() {
        Project project = new Project(UUID.randomUUID(), "Test project", "Test description");

        entityManager.persistAndFlush(project);

        assertThat(project.getId()).isNotNull();
    }

    @Test
    @DisplayName("Persists all project fields")
    void persistsAllProjectFields() {
        UUID ownerId = UUID.randomUUID();

        Project project = new Project(ownerId, "Test project", "Test description");

        entityManager.persistAndFlush(project);
        entityManager.clear();

        Project persisted = entityManager.find(Project.class, project.getId());

        assertThat(persisted).isNotNull();
        assertThat(persisted.getOwnerId()).isEqualTo(ownerId);
        assertThat(persisted.getName()).isEqualTo("Test project");
        assertThat(persisted.getDescription()).isEqualTo("Test description");
    }

    @Test
    @DisplayName("Generates creation and update timestamps")
    void generatesTimestampsWhenPersisted() {
        Project project = new Project(UUID.randomUUID(), "Test project", null);

        entityManager.persistAndFlush(project);

        assertThat(project.getCreatedAt()).isNotNull();
        assertThat(project.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("Creation timestamp is not updated when project changes")
    void creationTimestampRemainsUnchangedWhenUpdated() throws InterruptedException {
        Project project = new Project(UUID.randomUUID(), "Original name", null);

        entityManager.persistAndFlush(project);

        var originalCreatedAt = project.getCreatedAt();

        Thread.sleep(10);

        project.update("Updated name", "Updated description");

        entityManager.persistAndFlush(project);
        entityManager.clear();

        Project updated = entityManager.find(Project.class, project.getId());

        assertThat(updated).isNotNull();
        assertThat(updated.getCreatedAt()).isEqualTo(originalCreatedAt);
        assertThat(updated.getUpdatedAt()).isNotNull();
        assertThat(updated.getName()).isEqualTo("Updated name");
    }

    @Test
    @DisplayName("Allows project without description")
    void allowsNullDescription() {
        Project project = new Project(UUID.randomUUID(), "Test project", null);

        entityManager.persistAndFlush(project);
        entityManager.clear();

        Project persisted = entityManager.find(Project.class, project.getId());

        assertThat(persisted).isNotNull();
        assertThat(persisted.getDescription()).isNull();
    }
}
