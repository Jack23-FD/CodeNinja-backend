package com.zeno.service;

import com.zeno.entity.Project;
import com.zeno.entity.SiteFile;
import com.zeno.entity.User;
import com.zeno.repository.ProjectRepository;
import com.zeno.repository.SiteFileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final SiteFileRepository siteFileRepository;

    @Value("${project.upload-dir}")
    private String uploadDir;

    private static final Pattern NONLATIN = Pattern.compile("[^\\w-]");
    private static final Pattern WHITESPACE = Pattern.compile("[\\s]");

    public Project uploadProject(User user, String projectName, MultipartFile zipFile) throws IOException {
        String slugBase = WHITESPACE.matcher(projectName).replaceAll("-");
        slugBase = NONLATIN.matcher(slugBase).replaceAll("").toLowerCase();
        if (slugBase.isEmpty()) slugBase = "project";
        String projectSlug = slugBase + "-" + UUID.randomUUID().toString().substring(0, 8);
        
        Path projectUploadPath = Paths.get(uploadDir, projectSlug);
        
        Files.createDirectories(projectUploadPath);

        // Extract ZIP
        extractZip(zipFile, projectUploadPath);

        // Create Project Entry
        Project project = Project.builder()
                .user(user)
                .projectName(projectName)
                .projectSlug(projectSlug)
                .uploadPath(projectSlug)
                .build();
        
        project = projectRepository.save(project);

        // Scan for files
        List<String> htmlFiles = new ArrayList<>();
        scanHtmlFiles(projectUploadPath, "", htmlFiles);

        // Determine main file
        String mainFilePath = determineMainFile(htmlFiles);

        // Save files to DB
        for (String filePath : htmlFiles) {
            boolean isMain = filePath.equals(mainFilePath);
            SiteFile siteFile = SiteFile.builder()
                    .project(project)
                    .fileName(Paths.get(filePath).getFileName().toString())
                    .filePath(filePath)
                    .mainFile(isMain)
                    .build();
            siteFileRepository.save(siteFile);
        }

        return project;
    }

    private void extractZip(MultipartFile zipFile, Path targetDir) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(zipFile.getInputStream())) {
            ZipEntry zipEntry = zis.getNextEntry();
            while (zipEntry != null) {
                File newFile = newFile(targetDir.toFile(), zipEntry);
                if (zipEntry.isDirectory()) {
                    if (!newFile.isDirectory() && !newFile.mkdirs()) {
                        throw new IOException("Failed to create directory " + newFile);
                    }
                } else {
                    File parent = newFile.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("Failed to create directory " + parent);
                    }

                    try (FileOutputStream fos = new FileOutputStream(newFile)) {
                        byte[] buffer = new byte[1024];
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            fos.write(buffer, 0, len);
                        }
                    }
                }
                zipEntry = zis.getNextEntry();
            }
            zis.closeEntry();
        }
    }

    private File newFile(File destinationDir, ZipEntry zipEntry) throws IOException {
        File destFile = new File(destinationDir, zipEntry.getName());

        String destDirPath = destinationDir.getCanonicalPath();
        String destFilePath = destFile.getCanonicalPath();

        if (!destFilePath.startsWith(destDirPath + File.separator)) {
            throw new IOException("Entry is outside of the target dir: " + zipEntry.getName());
        }

        return destFile;
    }

    private void scanHtmlFiles(Path currentPath, String relativePath, List<String> htmlFiles) throws IOException {
        System.out.println("Scanning directory: " + currentPath + " with relative: " + relativePath);
        Files.list(currentPath).forEach(path -> {
            try {
                String subPath = relativePath.isEmpty() ? path.getFileName().toString() : relativePath + "/" + path.getFileName().toString();
                if (Files.isDirectory(path)) {
                    scanHtmlFiles(path, subPath, htmlFiles);
                } else {
                    if (subPath.toLowerCase().endsWith(".html")) {
                        System.out.println("Found HTML file: " + subPath);
                        htmlFiles.add(subPath);
                    }
                }
            } catch (IOException e) {
                System.err.println("Error during file scanning: " + e.getMessage());
                throw new RuntimeException("Error scanning files", e);
            }
        });
    }

    private String determineMainFile(List<String> htmlFiles) {
        if (htmlFiles.isEmpty()) return null;

        // 1. Try to find "index.html" specifically (root or anywhere)
        // Prioritize the one closest to the root (fewest segments)
        return htmlFiles.stream()
                .filter(p -> {
                    String lower = p.toLowerCase();
                    return lower.equals("index.html") || lower.endsWith("/index.html");
                })
                .min(Comparator.comparingInt(p -> p.split("/").length))
                // 2. Fallback to the first detected HTML file in the list
                .orElse(htmlFiles.get(0));
    }

    public List<Project> getUserProjects(Long userId) {
        return projectRepository.findByUserId(userId);
    }
    
    public Project getProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new RuntimeException("Project not found"));
    }

    public List<SiteFile> getProjectFiles(Long projectId) {
        return siteFileRepository.findByProjectId(projectId);
    }

    public void deleteProject(Long projectId, Long userId) {
        Project project = getProject(projectId);
        if (!project.getUser().getId().equals(userId)) {
            throw new RuntimeException("Unauthorized");
        }
        
        // Delete records
        projectRepository.delete(project); // Cascade deletes SiteFiles

        // Delete files from disk
        Path projectPath = Paths.get(uploadDir, project.getUploadPath());
        try {
            FileSystemUtils.deleteRecursively(projectPath);
        } catch (IOException e) {
            System.err.println("Failed to delete project directory: " + projectPath);
        }
    }
}
