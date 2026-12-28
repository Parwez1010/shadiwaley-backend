package com.shadiwaley.server.media.infrastructure.storage;

import com.shadiwaley.server.media.application.storage.FileStorageService;
import com.shadiwaley.server.media.application.storage.StoredFile;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;

@Service
@ConditionalOnProperty(
        name = "app.storage.provider",
        havingValue = "local",
        matchIfMissing = true
)
public class LocalFileStorageService implements FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorageService.class);

    @Value("${app.storage.local-upload-dir:./uploads}")
    private String localUploadDir;

    @PostConstruct
    public void init() {
        System.out.println("ACTIVE STORAGE PROVIDER: LOCAL (uploadDir=" + localUploadDir + ")");
    }

    @Override
    public StoredFile store(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Cannot store an empty or null file");
        }

        try {
            String originalFileName = sanitizeFileName(file.getOriginalFilename());
            String extension = extractExtension(originalFileName);
            String storedFileName = UUID.randomUUID() + extension;

            String normalizedFolder = normalizeFolder(folder);
            Path basePath = Paths.get(localUploadDir).toAbsolutePath().normalize();
            Path folderPath = basePath.resolve(normalizedFolder).normalize();

            // Guard against directory traversal outside localUploadDir
            if (!folderPath.startsWith(basePath)) {
                log.warn("Path traversal attempt in folder: {}", folder);
                throw new AccessDeniedException("Invalid target folder path");
            }

            Files.createDirectories(folderPath);

            Path targetPath = folderPath.resolve(storedFileName).normalize();
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

            String storageKey = normalizedFolder + "/" + storedFileName;

            return new StoredFile(
                    originalFileName,
                    storedFileName,
                    storageKey,
                    file.getContentType() != null ? file.getContentType() : "application/octet-stream",
                    file.getSize()
            );

        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (IOException ex) {
            log.error("File upload failed for folder [{}]: {}", folder, ex.getMessage());
            throw new IllegalArgumentException("File upload failed. Please try again.");
        }
    }

    private String sanitizeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "uploaded-file";
        }
        return Paths.get(fileName).getFileName().toString();
    }

    private String extractExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf(".");
        if (dotIndex == -1) {
            return "";
        }
        return fileName.substring(dotIndex);
    }

    private String normalizeFolder(String folder) {
        if (folder == null || folder.isBlank()) {
            return "misc";
        }
        return folder.replace("\\", "/").replaceAll("^/+", "").replaceAll("/+$", "");
    }

    @Override
    public byte[] load(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new IllegalArgumentException("Storage key must not be blank");
        }

        Path basePath = Paths.get(localUploadDir).toAbsolutePath().normalize();
        Path resolvedPath = basePath.resolve(storageKey).normalize();

        // Path traversal protection: ensure the resolved path does not escape the configured localUploadDir
        if (!resolvedPath.startsWith(basePath)) {
            log.warn("Path traversal attempt detected with storageKey: {}", storageKey);
            throw new AccessDeniedException("Access denied: Invalid storage path");
        }

        // Backward compatibility: If the file is not found inside localUploadDir,
        // also check if storageKey is an existing file relative to the project working directory
        if (!Files.exists(resolvedPath)) {
            Path directPath = Paths.get(storageKey).normalize().toAbsolutePath();
            Path rootPath = Paths.get(".").toAbsolutePath().normalize();
            if (directPath.startsWith(rootPath) && Files.exists(directPath) && Files.isRegularFile(directPath)) {
                resolvedPath = directPath;
            }
        }

        if (!Files.exists(resolvedPath) || !Files.isRegularFile(resolvedPath)) {
            log.warn("Local media file not found on disk at resolved path: {}", resolvedPath);
            throw new EntityNotFoundException("Media file not found in local storage: " + storageKey);
        }

        try {
            return Files.readAllBytes(resolvedPath);
        } catch (IOException ex) {
            log.error("I/O error reading local media file at [{}]: {}", resolvedPath, ex.getMessage());
            throw new RuntimeException("Unable to read file from local storage", ex);
        }
    }
}
