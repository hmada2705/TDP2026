package com.att.tdp.issueflow.attachment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Stores attachment bytes on local disk; only the resulting path/metadata is persisted in the DB. */
@Service
public class FileStorageService {

    private final Path storageDir;

    public FileStorageService(@Value("${issueflow.attachments.storage-dir}") String storageDir) {
        this.storageDir = Path.of(storageDir);
        try {
            Files.createDirectories(this.storageDir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create attachment storage directory: " + storageDir, e);
        }
    }

    public String store(MultipartFile file) {
        String storedName = UUID.randomUUID() + "-" + sanitize(file.getOriginalFilename());
        Path target = storageDir.resolve(storedName);
        try {
            file.transferTo(target);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to store uploaded file", e);
        }
        return target.toString();
    }

    public void delete(String storagePath) {
        try {
            Files.deleteIfExists(Path.of(storagePath));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to delete stored file: " + storagePath, e);
        }
    }

    private String sanitize(String filename) {
        if (filename == null || filename.isBlank()) {
            return "file";
        }
        return filename.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
