package com.cmsteamwork.cms.media;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;

/**
 * 媒体相关的 Web 装配（architecture §5.4：E 声明 multipart 解析器）。
 *
 * <p>放在本模块而不是 {@code config/WebMvcConfig}，避免改动 B 的配置类；
 * {@code @ComponentScan} 会扫到本类。Spring MVC 按名字 {@code multipartResolver} 查找该 Bean，
 * 大小上限由 {@code web.xml} 里 DispatcherServlet 的 {@code <multipart-config>} 决定。
 */
@Configuration
public class MediaConfig {

    @Bean("multipartResolver")
    public MultipartResolver multipartResolver() {
        return new StandardServletMultipartResolver();
    }
}
