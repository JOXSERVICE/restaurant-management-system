package com.restaurant;

import com.restaurant.service.MenuImageStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuImageStorageServiceTest {
    @TempDir
    Path uploadDirectory;

    @Test
    void storesValidatedImageAndReturnsPublicUrl() throws Exception {
        ByteArrayOutputStream imageBytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB), "png", imageBytes);
        MenuImageStorageService service = new MenuImageStorageService(uploadDirectory.toString());

        String url = service.store(new MockMultipartFile("file", "menu.png", "image/png", imageBytes.toByteArray()));

        assertTrue(url.matches("/uploads/[a-f0-9-]+\\.png"));
        assertTrue(Files.isRegularFile(uploadDirectory.resolve(url.substring("/uploads/".length()))));
    }

    @Test
    void rejectsNonImageContent() {
        MenuImageStorageService service = new MenuImageStorageService(uploadDirectory.toString());
        MockMultipartFile file = new MockMultipartFile("file", "menu.png", "image/png", "not an image".getBytes());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.store(file));

        assertEquals("The selected file is not a supported image.", error.getMessage());
    }
}
