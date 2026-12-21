package cn.com.css.system.storage.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.storage.FileStorageService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@link FileStorageService} 的默认实现。
 */
@Service
public class FileStorageServiceImpl implements FileStorageService {

    /** 单文件上限 3MB，与 spring.servlet.multipart 配置保持一致 */
    private static final long MAX_SIZE = 3L * 1024 * 1024;
    private static final List<String> ALLOWED_EXT = List.of("png", "jpg", "jpeg", "webp");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    private final Path root;

    public FileStorageServiceImpl(@Value("${app.storage.root:./data/uploads}") String root) {
        this.root = Paths.get(root).toAbsolutePath().normalize();
    }

    @Override
    public String save(MultipartFile file, String category) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要上传的文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException("文件不能超过 3MB");
        }
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        ext = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BizException("仅支持 PNG / JPG / WEBP 图片");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new BizException("仅支持图片文件");
        }
        String relative = category + "/" + LocalDate.now().format(MONTH) + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path target = resolve(relative);
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(target.getParent());
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BizException("文件保存失败：" + e.getMessage());
        }
        return relative;
    }

    @Override
    public Path resolve(String relative) {
        if (!StringUtils.hasText(relative)) {
            throw new BizException("文件不存在");
        }
        Path path = root.resolve(relative).normalize();
        if (!path.startsWith(root)) {
            throw new BizException("文件路径非法");
        }
        return path;
    }

    @Override
    public boolean exists(String relative) {
        return StringUtils.hasText(relative) && Files.isRegularFile(resolve(relative));
    }

    @Override
    public void delete(String relative) {
        if (!StringUtils.hasText(relative)) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(relative));
        } catch (IOException ignored) {
            // 旧文件清理失败不影响业务主流程
        }
    }
}
