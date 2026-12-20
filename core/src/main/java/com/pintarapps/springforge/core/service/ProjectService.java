package com.pintarapps.springforge.core.service;

import com.pintarapps.springforge.core.entity.Project;
import com.pintarapps.springforge.core.model.request.CreateProjectRequest;
import com.pintarapps.springforge.core.model.request.UpdateProjectRequest;
import com.pintarapps.springforge.core.model.response.ProjectResponse;
import com.pintarapps.springforge.core.repository.ProjectRepository;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ProjectService {

    private final ProjectRepository projectRepository;

    public ProjectService(ProjectRepository projectRepository) {
        this.projectRepository = projectRepository;
    }

    public List<ProjectResponse> getAll(UUID ownerId) {
        return projectRepository.findAllByOwnerId(ownerId).stream().map(ProjectResponse::from).toList();
    }

    public ProjectResponse getById(UUID id, UUID ownerId) {
        return ProjectResponse.from(findProject(id, ownerId));
    }

    @Transactional
    public ProjectResponse create(UUID ownerId, @NonNull CreateProjectRequest request) {
        Project project = new Project(ownerId, request.name(), request.description());
        return ProjectResponse.from(projectRepository.saveAndFlush(project));
    }

    @Transactional
    public ProjectResponse update(UUID id, UUID ownerId, @NonNull UpdateProjectRequest request) {
        Project project = findProject(id, ownerId);
        project.setName(request.name());
        project.setDescription(request.description());
        return ProjectResponse.from(projectRepository.saveAndFlush(project));
    }

    @Transactional
    public void delete(UUID id, UUID ownerId) {
        Project project = findProject(id, ownerId);
        projectRepository.delete(project);
    }

    private @NonNull Project findProject(UUID id, UUID ownerId) {
        return projectRepository.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found."));
    }
}
