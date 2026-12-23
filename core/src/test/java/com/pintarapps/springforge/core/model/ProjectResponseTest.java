package com.pintarapps.springforge.core.model;

import com.pintarapps.springforge.core.entity.Project;
import com.pintarapps.springforge.core.model.response.ProjectResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectResponseTest {

    @Test
    @DisplayName("Maps project fields correctly")
    void mapsProjectFields() {
        UUID ownerId = UUID.randomUUID();

        Project project = new Project(ownerId, "Test project", "Test description");

        ProjectResponse response = ProjectResponse.from(project);

        assertThat(response).isNotNull();
        assertThat(response.id()).isNull();
        assertThat(response.name()).isEqualTo("Test project");
        assertThat(response.description()).isEqualTo("Test description");
        assertThat(response.createdAt()).isNull();
        assertThat(response.updatedAt()).isNull();
    }

    @Test
    @DisplayName("Maps project with null description")
    void mapsProjectWithNullDescription() {
        Project project = new Project(UUID.randomUUID(), "Test project", null);

        ProjectResponse response = ProjectResponse.from(project);

        assertThat(response).isNotNull();
        assertThat(response.name()).isEqualTo("Test project");
        assertThat(response.description()).isNull();
    }
}
