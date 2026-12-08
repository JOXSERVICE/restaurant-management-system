package com.restaurant.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class MenuImageStorageService {
    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;
    private static final long MAX_IMAGE_PIXELS = 12_000_000;
    private static final Map<String, String> EXTENSIONS = Map.of(
            "jpeg", "jpg",
            "jpg", "jpg",
            "png", "png",
            "gif", "gif",
            "bmp", "bmp");

    private final Path uploadDirectory;

    public MenuImageStorageService(@Value("${app.upload-dir:./uploads}") String uploadDirectory) {
        this.uploadDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize();
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Select an image file to upload.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("Image files must be 10 MB or smaller.");
        }
        String contentType = file.getContentType();
        if (contentType != null && !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new IllegalArgumentException("The selected file must be an image.");
        }

        byte[] contents;
        try {
            contents = file.getBytes();
        } catch (IOException exception) {
            throw new MenuImageStorageException("Could not read the uploaded image.", exception);
        }
        if (contents.length == 0 || contents.length > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("Image files must be non-empty and 10 MB or smaller.");
        }

        String extension;
        try {
            extension = validatedImageExtension(contents);
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new IllegalArgumentException("The selected file is not a valid image.");
        }

        try {
            String filename = UUID.randomUUID() + "." + extension;
            Path destination = uploadDirectory.resolve(filename).normalize();
            if (!destination.startsWith(uploadDirectory)) {
                throw new IllegalStateException("Invalid image upload path.");
            }
            Files.createDirectories(uploadDirectory);
            Files.write(destination, contents);
            return "/uploads/" + filename;
        } catch (IOException exception) {
            throw new MenuImageStorageException("Could not save the uploaded image.", exception);
        }
    }

    private String validatedImageExtension(byte[] contents) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(contents))) {
            if (input == null) {
                throw new IllegalArgumentException("The selected file is not a supported image.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("The selected file is not a supported image.");
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                String extension = EXTENSIONS.get(format);
                if (extension == null) {
                    throw new IllegalArgumentException("Use a JPEG, PNG, GIF, or BMP image.");
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > MAX_IMAGE_PIXELS) {
                    throw new IllegalArgumentException("Image dimensions are invalid or exceed 12 megapixels.");
                }
                if (reader.read(0) == null) {
                    throw new IllegalArgumentException("The selected file is not a valid image.");
                }
                return extension;
            } finally {
                reader.dispose();
            }
        }
    }
}
