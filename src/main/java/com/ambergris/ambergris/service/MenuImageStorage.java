package com.ambergris.ambergris.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MenuImageStorage {
    public static class ImageUploadException extends RuntimeException {
        public ImageUploadException(String message) { super(message); }
        public ImageUploadException(String message, Throwable cause) { super(message, cause); }
    }

    public record StoredImage(Resource resource, MediaType mediaType) {}

    private static final Logger log = LoggerFactory.getLogger(MenuImageStorage.class);
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final String URL_PREFIX = "/menu-images/";
    private static final Pattern FILE_NAME = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)");
    private final Path directory;

    public MenuImageStorage(@Value("${ambergris.menu-image.directory:uploads/menu}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public String save(MultipartFile file) {
        if (file == null || file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()) return null;
        if (file.isEmpty()) throw new ImageUploadException("Tệp ảnh không được để trống.");
        if (file.getSize() > MAX_BYTES) throw new ImageUploadException("Ảnh tối đa 5 MB.");
        Path target = null;
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length > MAX_BYTES) throw new ImageUploadException("Ảnh tối đa 5 MB.");
            String extension = extension(bytes);
            if (extension == null) throw new ImageUploadException("Chỉ chấp nhận ảnh JPG, PNG hoặc WebP hợp lệ.");
            Files.createDirectories(directory);
            String fileName = UUID.randomUUID() + "." + extension;
            target = directory.resolve(fileName);
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
            return URL_PREFIX + fileName;
        } catch (IOException ex) {
            if (target != null) {
                try { Files.deleteIfExists(target); } catch (IOException cleanup) { ex.addSuppressed(cleanup); }
            }
            throw new ImageUploadException("Không thể lưu ảnh. Vui lòng thử lại.", ex);
        }
    }

    public Optional<StoredImage> load(String fileName) {
        if (!FILE_NAME.matcher(fileName).matches()) return Optional.empty();
        Path path = directory.resolve(fileName);
        if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
        MediaType type = fileName.endsWith(".jpg") ? MediaType.IMAGE_JPEG
                : fileName.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.parseMediaType("image/webp");
        return Optional.of(new StoredImage(new FileSystemResource(path), type));
    }

    public void deleteOwned(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith(URL_PREFIX)) return;
        String fileName = imageUrl.substring(URL_PREFIX.length());
        if (!FILE_NAME.matcher(fileName).matches()) return;
        try {
            Files.deleteIfExists(directory.resolve(fileName));
        } catch (IOException ex) {
            log.warn("Could not delete menu image {}", fileName, ex);
        }
    }

    private static String extension(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff)
            return "jpg";
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N'
                && bytes[3] == 'G' && (bytes[4] & 0xff) == 13 && (bytes[5] & 0xff) == 10
                && (bytes[6] & 0xff) == 26 && (bytes[7] & 0xff) == 10) return "png";
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') return "webp";
        return null;
    }
}
