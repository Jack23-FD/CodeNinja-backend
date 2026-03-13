package com.zeno.controller;

import com.zeno.dto.ProjectResponse;
import com.zeno.entity.Project;
import com.zeno.entity.SiteFile;
import com.zeno.entity.User;
import com.zeno.service.ProjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @PostMapping("/upload")
    public ResponseEntity<ProjectResponse> uploadProject(
            @AuthenticationPrincipal User user,
            @RequestParam("name") String projectName,
            @RequestParam("file") MultipartFile file
    ) {
        try {
            if (file.isEmpty() || !file.getOriginalFilename().endsWith(".zip")) {
                return ResponseEntity.badRequest().build();
            }
            
            Project project = projectService.uploadProject(user, projectName, file);
            
            return ResponseEntity.ok(ProjectResponse.builder()
                    .id(project.getId())
                    .projectName(project.getProjectName())
                    .projectSlug(project.getProjectSlug())
                    .uploadPath(project.getUploadPath())
                    .createdAt(project.getCreatedAt())
                    .build());
        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping
    public ResponseEntity<List<ProjectResponse>> getUserProjects(
            @AuthenticationPrincipal User user
    ) {
        List<Project> projects = projectService.getUserProjects(user.getId());
        List<ProjectResponse> responses = projects.stream()
                .map(p -> ProjectResponse.builder()
                        .id(p.getId())
                        .projectName(p.getProjectName())
                        .projectSlug(p.getProjectSlug())
                        .uploadPath(p.getUploadPath())
                        .createdAt(p.getCreatedAt())
                        .build())
                .collect(Collectors.toList());
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/{id}/files")
    public ResponseEntity<List<SiteFile>> getProjectFiles(
            @PathVariable Long id,
            @AuthenticationPrincipal User user
    ) {
        // Additional security check could verify user owns project
        Project project = projectService.getProject(id);
        if (!project.getUser().getId().equals(user.getId())) {
            return ResponseEntity.status(403).build();
        }
        
        return ResponseEntity.ok(projectService.getProjectFiles(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProject(
            @PathVariable Long id,
            @AuthenticationPrincipal User user
    ) {
        projectService.deleteProject(id, user.getId());
        return ResponseEntity.noContent().build();
    }
}
