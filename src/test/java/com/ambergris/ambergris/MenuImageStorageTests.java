package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ambergris.ambergris.service.MenuImageStorage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

class MenuImageStorageTests {
    @TempDir Path directory;

    @Test
    void storesAndRemovesARealImageOutsideTheClasspath() {
        MenuImageStorage storage = new MenuImageStorage(directory.toString());
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/Xq0AAAAASUVORK5CYII=");
        String url = storage.save(new MockMultipartFile("imageFile", "dish.png", "image/png", png));
        String fileName = url.substring("/menu-images/".length());
        assertTrue(Files.exists(directory.resolve(fileName)));
        assertEquals(MediaType.IMAGE_PNG, storage.load(fileName).orElseThrow().mediaType());
        storage.deleteOwned(url);
        assertFalse(Files.exists(directory.resolve(fileName)));
    }

    @Test
    void rejectsInvalidContentOversizedFilesAndTraversal() {
        MenuImageStorage storage = new MenuImageStorage(directory.toString());
        assertThrows(MenuImageStorage.ImageUploadException.class,
                () -> storage.save(new MockMultipartFile("imageFile", "fake.png", "image/png", "not an image".getBytes())));
        assertThrows(MenuImageStorage.ImageUploadException.class,
                () -> storage.save(new MockMultipartFile("imageFile", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1])));
        assertTrue(storage.load("../private.txt").isEmpty());
    }
}
