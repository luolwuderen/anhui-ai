package cn.com.css.system.storage;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.storage.impl.FileStorageServiceImpl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void savesImageBelowRoot() {
        FileStorageService storage = new FileStorageServiceImpl(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile("file", "seal.png", "image/png", new byte[]{1, 2, 3});

        String relative = storage.save(file, "dept-seal");

        assertTrue(relative.startsWith("dept-seal/"));
        assertTrue(relative.endsWith(".png"));
        assertTrue(storage.exists(relative));
        assertTrue(storage.resolve(relative).startsWith(tempDir.toAbsolutePath().normalize()));
    }

    @Test
    void rejectsUnsupportedExtension() {
        FileStorageService storage = new FileStorageServiceImpl(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile("file", "seal.exe", "image/png", new byte[]{1});

        assertThrows(BizException.class, () -> storage.save(file, "dept-seal"));
    }

    @Test
    void rejectsNonImageContentType() {
        FileStorageService storage = new FileStorageServiceImpl(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile("file", "seal.png", "application/pdf", new byte[]{1});

        assertThrows(BizException.class, () -> storage.save(file, "dept-seal"));
    }

    @Test
    void rejectsEmptyFile() {
        FileStorageService storage = new FileStorageServiceImpl(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile("file", "seal.png", "image/png", new byte[0]);

        assertThrows(BizException.class, () -> storage.save(file, "dept-seal"));
    }

    @Test
    void blocksPathTraversal() {
        FileStorageService storage = new FileStorageServiceImpl(tempDir.toString());

        BizException error = assertThrows(BizException.class, () -> storage.resolve("../secret.png"));
        assertEquals("文件路径非法", error.getMessage());
    }
}
