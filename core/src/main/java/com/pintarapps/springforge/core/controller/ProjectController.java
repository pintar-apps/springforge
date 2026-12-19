package com.pintarapps.springforge.core.controller;

import com.pintarapps.springforge.core.model.request.CreateProjectRequest;
import com.pintarapps.springforge.core.model.request.UpdateProjectRequest;
import com.pintarapps.springforge.core.model.response.ProjectResponse;
import com.pintarapps.springforge.core.service.ProjectService;
import jakarta.validation.Valid;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/core/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    public List<ProjectResponse> getAll(@AuthenticationPrincipal Jwt jwt) {
        return projectService.getAll(getUserId(jwt));
    }

    @GetMapping("/{id}")
    public ProjectResponse getById(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return projectService.getById(id, getUserId(jwt));
    }

    @PostMapping
    public ResponseEntity<ProjectResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateProjectRequest request) {
        ProjectResponse response = projectService.create(getUserId(jwt), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    public ProjectResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody UpdateProjectRequest request) {
        return projectService.update(id, getUserId(jwt), request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        projectService.delete(id, getUserId(jwt));
        return ResponseEntity.noContent().build();
    }

    private @NonNull UUID getUserId(@NonNull Jwt jwt) {
        return UUID.fromString(Objects.requireNonNull(jwt.getSubject(), "JWT subject must not be null."));
    }
}
