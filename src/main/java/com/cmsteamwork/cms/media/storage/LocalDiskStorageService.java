package com.cmsteamwork.cms.media.storage;

import com.cmsteamwork.cms.media.MediaPaths;
import com.cmsteamwork.cms.common.enums.MediaUsage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * 本地磁盘存储实现（architecture §4.2）。
 *
 * <p>根目录由环境变量 / 配置 {@code cms.storage.root} 指定；不写默认值，缺则启动失败（fail-fast）。
 * 该目录<b>绝不能</b>出现在任何静态资源映射里，也不能被 Nginx 直接服务（INV-05）。
 */
@Component
public class LocalDiskStorageService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalDiskStorageService.class);

    private final Path root;

    public LocalDiskStorageService(@Value("${cms.storage.root}") String storageRoot) {
        this.root = Paths.get(storageRoot).toAbsolutePath().normalize();
    }

    @Override
    public String store(MediaUsage usage, String storageKey, String extension, InputStream in, long size) throws IOException {
        validateSegment(storageKey);
        validateSegment(extension);
        String relativePath = MediaPaths.relativePath(usage, storageKey, extension);
        Path target = MediaPaths.resolveWithin(root, relativePath);
        Files.createDirectories(target.getParent());
        // 先写到临时文件再原子移动，避免读到半写文件；存储文件名不可原地覆盖（BR-MEDIA-002），
        // 这里 storageKey 是新 UUID，正常不会冲突；若极端冲突则 REPLACE_EXISTING 保证写入完整。
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            long copied = Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
            if (size >= 0 && copied != size) {
                Files.deleteIfExists(temp);
                throw new IOException("写入大小不匹配: 期望 " + size + " 实际 " + copied);
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(temp);
            throw e;
        }
        log.debug("媒体落盘: {}", relativePath);
        return relativePath;
    }

    @Override
    public InputStream open(String relativePath) throws IOException {
        return Files.newInputStream(MediaPaths.resolveWithin(root, relativePath));
    }

    @Override
    public boolean delete(String relativePath) {
        try {
            return Files.deleteIfExists(MediaPaths.resolveWithin(root, relativePath));
        } catch (IOException e) {
            log.warn("删除媒体文件失败: {} -> {}", relativePath, e.toString());
            return false;
        }
    }

    @Override
    public boolean exists(String relativePath) {
        return Files.exists(MediaPaths.resolveWithin(root, relativePath));
    }

    @Override
    public Resource resource(String relativePath) {
        Path path = MediaPaths.resolveWithin(root, relativePath);
        return Files.exists(path) ? new FileSystemResource(path) : null;
    }

    /** 拒绝包含路径分隔符或 {@code ..} 的片段，防穿越。 */
    private void validateSegment(String segment) {
        if (segment == null || segment.isEmpty()
                || segment.indexOf('/') >= 0 || segment.indexOf('\\') >= 0
                || segment.contains("..")) {
            throw new IllegalArgumentException("非法的存储路径片段: " + segment);
        }
    }
}
