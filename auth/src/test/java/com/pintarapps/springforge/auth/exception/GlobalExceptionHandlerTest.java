package com.pintarapps.springforge.auth.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController()).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("Returns 400 when request validation fails")
    void returnsBadRequestWhenValidationFails() throws Exception {
        mockMvc.perform(post("/test/validation").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    @DisplayName("Returns 404 when resource does not exist")
    void returnsNotFoundWhenResourceDoesNotExist() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Resource not found."));
    }

    @Test
    @DisplayName("Returns 405 when HTTP method is not supported")
    void returnsMethodNotAllowedWhenMethodIsUnsupported() throws Exception {
        mockMvc.perform(post("/test/method")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("Returns 500 without exposing internal exception details")
    void returnsInternalServerErrorWithoutExposingDetails() throws Exception {
        mockMvc.perform(get("/test/internal-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred."));
    }

    @RestController
    @RequestMapping("/test")
    static class TestController {

        @PostMapping("/validation")
        void validateRequest(@Valid @RequestBody TestRequest ignored) {
        }

        @GetMapping("/not-found")
        void notFound() {
            throw new ResponseStatusException(NOT_FOUND, "Resource not found.");
        }

        @GetMapping("/method")
        void getMethod() {
        }

        @GetMapping("/internal-error")
        void internalError() {
            throw new IllegalStateException("Sensitive internal implementation details.");
        }
    }

    record TestRequest(@NotBlank String name) {
    }
}
