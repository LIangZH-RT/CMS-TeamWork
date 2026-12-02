package com.cmsteamwork.cms.media.storage;

import com.cmsteamwork.cms.common.enums.MediaUsage;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

/**
 * 文件存储抽象（architecture §2.6）。本期实现是本地磁盘 {@link LocalDiskStorageService}，
 * 后续替换为对象存储只需换实现。
 *
 * <p>四个核心方法：{@link #store} 落盘、{@link #open} 读、{@link #delete} 删、{@link #exists} 判存在；
 * 另加 {@link #resource} 用于流式输出与 Range 请求。
 */
public interface StorageService {

    /**
     * 写入文件，返回相对存储根目录的相对路径（如 {@code cover/uuid.jpg}）。
     *
     * @param usage       用途，决定子目录（cover / inline / audio）
     * @param storageKey  系统生成的文件名主体（UUID，不含扩展名）
     * @param extension   存储扩展名（不含点），由服务端按真实格式判定
     * @param in          文件内容流
     * @param size        字节数，用于校验完整性
     */
    String store(MediaUsage usage, String storageKey, String extension, InputStream in, long size) throws IOException;

    /** 读取文件内容；文件不存在抛 FileNotFoundException（或返回上层判定 404）。 */
    InputStream open(String relativePath) throws IOException;

    /** 删除文件；返回是否实际删除了一个存在的文件。 */
    boolean delete(String relativePath);

    boolean exists(String relativePath);

    /** 返回用于流式输出的 Resource；文件不存在时返回 {@code null}。 */
    Resource resource(String relativePath);
}
