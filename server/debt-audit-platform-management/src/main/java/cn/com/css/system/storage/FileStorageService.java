package cn.com.css.system.storage;

import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;

/**
 * 本地文件存储：印章等附件按「类别/年月/UUID.扩展名」落盘到文件系统，
 * 数据库中只保存相对路径，读取时统一经鉴权接口输出，不暴露物理目录。
 */
public interface FileStorageService {

    /**
     * 保存上传文件，返回相对路径（形如 dept-seal/202612/xxxx.png）。
     */
    String save(MultipartFile file, String category);

    /**
     * 相对路径解析为物理路径，禁止越出存储根目录。
     */
    Path resolve(String relative);

    boolean exists(String relative);

    void delete(String relative);
}
