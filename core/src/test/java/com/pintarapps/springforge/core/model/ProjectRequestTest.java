package com.pintarapps.springforge.core.model;

import com.pintarapps.springforge.core.model.request.CreateProjectRequest;
import com.pintarapps.springforge.core.model.request.UpdateProjectRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectRequestTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        validatorFactory.close();
    }

    @Test
    @DisplayName("Accepts valid create project request")
    void acceptsValidCreateProjectRequest() {
        CreateProjectRequest request = new CreateProjectRequest("Test project", "Test description");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    @DisplayName("Rejects create request with blank name")
    void rejectsCreateRequestWithBlankName() {
        CreateProjectRequest request = new CreateProjectRequest("   ", "Test description");

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("name");
    }

    @Test
    @DisplayName("Rejects create request with name longer than 100 characters")
    void rejectsCreateRequestWithLongName() {
        CreateProjectRequest request = new CreateProjectRequest("A".repeat(101), "Test description");

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("name");
    }

    @Test
    @DisplayName("Rejects create request with description longer than 500 characters")
    void rejectsCreateRequestWithLongDescription() {
        CreateProjectRequest request = new CreateProjectRequest("Test project", "A".repeat(501));

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("description");
    }

    @Test
    @DisplayName("Accepts valid update project request")
    void acceptsValidUpdateProjectRequest() {
        UpdateProjectRequest request = new UpdateProjectRequest("Updated project", "Updated description");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    @DisplayName("Rejects update request with blank name")
    void rejectsUpdateRequestWithBlankName() {
        UpdateProjectRequest request = new UpdateProjectRequest("", "Updated description");

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("name");
    }

    @Test
    @DisplayName("Rejects update request with name longer than 100 characters")
    void rejectsUpdateRequestWithLongName() {
        UpdateProjectRequest request = new UpdateProjectRequest("A".repeat(101), "Updated description");

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("name");
    }

    @Test
    @DisplayName("Rejects update request with description longer than 500 characters")
    void rejectsUpdateRequestWithLongDescription() {
        UpdateProjectRequest request = new UpdateProjectRequest("Updated project", "A".repeat(501));

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("description");
    }
}
