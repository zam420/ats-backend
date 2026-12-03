package com.deepconnect.ats.tenant.controller;

import java.nio.file.Path;

import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

final class TenantImageResponse {
    private TenantImageResponse() {}

    static ResponseEntity<FileSystemResource> of(Path path) {
        String fileName = path.getFileName().toString();
        MediaType type = fileName.endsWith(".ico") ? MediaType.parseMediaType("image/x-icon")
                : fileName.endsWith(".svg") ? MediaType.parseMediaType("image/svg+xml")
                : fileName.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type)
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(path));
    }
}
