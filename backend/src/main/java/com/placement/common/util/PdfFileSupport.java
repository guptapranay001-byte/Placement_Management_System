package com.placement.common.util;

import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.PayloadTooLargeException;
import com.placement.common.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

/**
 * Shared validation, path-traversal-safe filesystem storage, and download response helpers
 * for private PDF documents (resumes and offer letters).
 */
@Slf4j
public final class PdfFileSupport {

    private static final String PDF_CONTENT_TYPE = MediaType.APPLICATION_PDF_VALUE;
    private static final String PDF_EXTENSION = ".pdf";
    private static final int MIN_PDF_BYTES = 12;
    private static final int EOF_TAIL_SCAN_BYTES = 2048;

    private PdfFileSupport() {
    }

    public static ValidatedPdf validatePdf(
            MultipartFile file,
            long maxAllowedBytes,
            String documentLabel,
            String defaultFilename
    ) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException(documentLabel + " file must not be empty");
        }
        if (file.getSize() > maxAllowedBytes) {
            throw new PayloadTooLargeException(
                    documentLabel + " file exceeds the maximum allowed size of " + maxAllowedBytes + " bytes"
            );
        }

        String sanitizedFilename = sanitizeFilename(file.getOriginalFilename(), defaultFilename);
        if (!sanitizedFilename.toLowerCase(Locale.ROOT).endsWith(PDF_EXTENSION)) {
            throw new BadRequestException("Only PDF (.pdf) " + documentLabel.toLowerCase(Locale.ROOT) + " files are allowed");
        }

        String normalizedContentType = normalizeMimeType(file.getContentType());
        if (!PDF_CONTENT_TYPE.equals(normalizedContentType)) {
            throw new BadRequestException("Invalid content type. Only application/pdf is allowed");
        }

        byte[] content = readBytes(file, maxAllowedBytes, documentLabel);
        if (!hasValidPdfSignature(content)) {
            throw new BadRequestException("Uploaded file content is not a valid PDF document");
        }

        return new ValidatedPdf(sanitizedFilename, PDF_CONTENT_TYPE, content.length, content);
    }

    public static String sanitizeFilename(String rawFilename, String defaultFilename) {
        if (rawFilename == null || rawFilename.isBlank()) {
            return defaultFilename;
        }
        String unixPath = rawFilename.replace('\\', '/').replace("\0", "");
        int lastSlash = unixPath.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? unixPath.substring(lastSlash + 1) : unixPath;
        String cleaned = baseName
                .replaceAll("[\\p{Cntrl}\"<>|?*:]", "_")
                .trim();

        if (cleaned.isEmpty() || ".".equals(cleaned) || "..".equals(cleaned)) {
            return defaultFilename;
        }
        if (cleaned.length() > 255) {
            int extStart = Math.max(0, 255 - PDF_EXTENSION.length());
            if (cleaned.toLowerCase(Locale.ROOT).endsWith(PDF_EXTENSION)) {
                return cleaned.substring(0, extStart) + PDF_EXTENSION;
            }
            return cleaned.substring(0, 255);
        }
        return cleaned;
    }

    public static Path initializeRoot(String storageDir, String storageLabel) {
        Path root = Paths.get(storageDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
            return root;
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize " + storageLabel + " storage directory: " + root, ex);
        }
    }

    public static StoredPdf storePdf(
            Path rootLocation,
            String subDirectory,
            byte[] content,
            String storageLabel
    ) {
        String storageFilename = UUID.randomUUID() + PDF_EXTENSION;
        String storageKey = subDirectory + "/" + storageFilename;
        Path targetPath = resolveSafePath(rootLocation, storageKey, storageLabel);

        try {
            Files.createDirectories(targetPath.getParent());
            Files.write(targetPath, content, StandardOpenOption.CREATE_NEW);
            return new StoredPdf(storageFilename, storageKey, targetPath);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write " + storageLabel + " file to secure storage", ex);
        }
    }

    public static Resource loadAsResource(
            Path rootLocation,
            String storageKey,
            String missingMessage,
            String storageLabel
    ) {
        Path targetPath = resolveSafePath(rootLocation, storageKey, storageLabel);
        if (!Files.exists(targetPath) || !Files.isRegularFile(targetPath) || !Files.isReadable(targetPath)) {
            throw new ResourceNotFoundException(missingMessage);
        }
        return new PathResource(targetPath);
    }

    public static void deleteRequired(
            Path rootLocation,
            String storageKey,
            String errorMessage,
            String storageLabel
    ) {
        Path targetPath = resolveSafePath(rootLocation, storageKey, storageLabel);
        try {
            Files.deleteIfExists(targetPath);
        } catch (IOException ex) {
            throw new IllegalStateException(errorMessage, ex);
        }
    }

    public static void deleteQuietly(Path rootLocation, String storageKey, String storageLabel) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        try {
            Path targetPath = resolveSafePath(rootLocation, storageKey, storageLabel);
            Files.deleteIfExists(targetPath);
        } catch (RuntimeException | IOException ex) {
            log.warn("Failed to clean up {} file {}: {}", storageLabel, storageKey, ex.getMessage());
        }
    }

    public static Path resolveSafePath(Path rootLocation, String storageKey, String storageLabel) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..") || storageKey.contains("\0")) {
            throw new BadRequestException("Invalid " + storageLabel + " storage path");
        }
        Path resolved = rootLocation.resolve(storageKey).normalize();
        if (!resolved.startsWith(rootLocation)) {
            throw new BadRequestException("Path traversal detected in " + storageLabel + " storage key");
        }
        return resolved;
    }

    public static ResponseEntity<Resource> toDownloadResponse(
            Resource resource,
            String originalFilename,
            long fileSize
    ) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(originalFilename, StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(fileSize)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .body(resource);
    }

    private static String normalizeMimeType(String rawContentType) {
        if (rawContentType == null) {
            return "";
        }
        int semicolonIndex = rawContentType.indexOf(';');
        String baseType = semicolonIndex >= 0 ? rawContentType.substring(0, semicolonIndex) : rawContentType;
        return baseType.trim().toLowerCase(Locale.ROOT);
    }

    private static byte[] readBytes(MultipartFile file, long maxAllowedBytes, String documentLabel) {
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length > maxAllowedBytes) {
                throw new PayloadTooLargeException(
                        documentLabel + " file exceeds the maximum allowed size of " + maxAllowedBytes + " bytes"
                );
            }
            return bytes;
        } catch (IOException ex) {
            throw new BadRequestException("Failed to read uploaded " + documentLabel.toLowerCase(Locale.ROOT) + " file");
        }
    }

    private static boolean hasValidPdfSignature(byte[] content) {
        if (content.length < MIN_PDF_BYTES) {
            return false;
        }
        if (content[0] != '%' || content[1] != 'P' || content[2] != 'D' || content[3] != 'F' || content[4] != '-') {
            return false;
        }
        byte major = content[5];
        byte dot = content[6];
        byte minor = content[7];
        if ((major != '1' && major != '2') || dot != '.' || minor < '0' || minor > '9') {
            return false;
        }

        int tailStart = Math.max(0, content.length - EOF_TAIL_SCAN_BYTES);
        String tail = new String(content, tailStart, content.length - tailStart, StandardCharsets.US_ASCII);
        return tail.contains("%%EOF");
    }

    public record ValidatedPdf(
            String originalFilename,
            String contentType,
            long fileSize,
            byte[] content
    ) {
    }

    public record StoredPdf(
            String storageFilename,
            String storageKey,
            Path absolutePath
    ) {
    }
}
