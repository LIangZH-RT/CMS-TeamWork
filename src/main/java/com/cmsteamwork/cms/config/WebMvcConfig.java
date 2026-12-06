package com.cmsteamwork.cms.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cmsteamwork.cms.auth.AuthInterceptor;
import com.cmsteamwork.cms.auth.CsrfInterceptor;
import com.cmsteamwork.cms.security.ArticleScopeBinder;
import com.cmsteamwork.cms.security.AuthzWhitelist;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.validation.Validator;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Spring MVC 装配（B 负责，architecture.md §2.10、§5.1“拦截器顺序”条）。
 *
 * <p><b>拦截器顺序是安全语义，不是风格问题</b>：
 * {@code AuthInterceptor}（401）→ {@code CsrfInterceptor}（403）→ 权限切面（404）→ 状态闸（409）。
 * 三者都在参数绑定之前执行，所以 401、403 一定先于任何 400（api-spec §2.3）。
 *
 * <p>这里<b>不做</b>的两件事，都是有意的：
 * <ul>
 *   <li>拦截器只判“是否已登录”，<b>不判角色或权限</b>——授权只在
 *       {@code PermissionAspect} 里判，避免两套授权并存（决策 D2）；</li>
 *   <li>不注册任何静态资源映射，{@code storage/} 不得有可直达路径（INV-05）。</li>
 * </ul>
 */
@Configuration
@EnableWebMvc
public class WebMvcConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final CsrfInterceptor csrfInterceptor;
    private final ArticleScopeBinder articleScopeBinder;
    private final ObjectMapper objectMapper;

    public WebMvcConfig(AuthInterceptor authInterceptor,
                        CsrfInterceptor csrfInterceptor,
                        ArticleScopeBinder articleScopeBinder,
                        ObjectMapper objectMapper) {
        this.authInterceptor = authInterceptor;
        this.csrfInterceptor = csrfInterceptor;
        this.articleScopeBinder = articleScopeBinder;
        this.objectMapper = objectMapper;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1) 认证：匿名入口之外的后台接口都要求有效会话，未登录 / 会话失效 → 401。
        //    这里只排除“匿名入口”；媒体出口 #29 / #43 不排除，由拦截器内部的“可选认证”模式处理
        //    （有会话就识别身份，没有也放行，任何情况都不返回 401）。
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(AuthzWhitelist.anonymousPathPatterns())
                .order(0);

        // 2) CSRF：除登录外所有改变状态的请求校验会话绑定令牌，缺失或不匹配 → 403
        registry.addInterceptor(csrfInterceptor)
                .addPathPatterns("/api/**")
                .order(1);

        // 3) 归属 scope：按路径与权限集设置 PUBLIC / ALL / OWNER，order 必须是 2（在认证、CSRF 之后）。
        //    它是全代码库唯一能设置 scope 的地方（ArticleScopeContext#set 是包级私有）。
        registry.addInterceptor(articleScopeBinder)
                .addPathPatterns("/api/**")
                .order(2);
    }

    /**
     * 用统一配置的 {@link ObjectMapper} 替换默认的 Jackson 转换器，
     * 但保留其余默认转换器（String、byte[]、表单等），避免只留一个转换器造成别处 406。
     */
    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        converters.removeIf(MappingJackson2HttpMessageConverter.class::isInstance);
        converters.add(0, new MappingJackson2HttpMessageConverter(objectMapper));
    }

    /**
     * 查询参数绑定：{@code List<String>} 类型的单个参数值不按逗号拆分。
     *
     * <p>默认转换器会把 {@code ?sort=updated_at,desc} 拆成两项，而契约里逗号是排序值的一部分
     * （api-spec §4.1），拆开后一律 {@code 400 40018}。#6 / #30 / #44 的 {@code sort} 都受影响，
     * 表现为列表整页加载失败。详见 {@link WholeValueStringListConverter}。
     */
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(WholeValueStringListConverter.INSTANCE);
    }

    /** Hibernate Validator 作为 MVC 校验器（{@code @Valid} 与 {@code @Validated} 共用）。 */
    @Bean
    public LocalValidatorFactoryBean validator() {
        return new LocalValidatorFactoryBean();
    }

    /**
     * multipart 解析器（architecture §2.10：<b>由 {@code WebMvcConfig} 声明</b>）。
     *
     * <p>Spring 6 已移除 {@code CommonsMultipartResolver}，改用 Servlet 3.0 的
     * {@link StandardServletMultipartResolver}；单文件 / 单请求大小上限写在
     * {@code web.xml} 的 DispatcherServlet {@code <multipart-config>}（单文件 20MB、单请求 25MB），
     * 按用途的细分上限（图片 5MB / 音频 20MB）由 {@code MediaService} 校验。
     *
     * <p>Bean 名必须是约定名 {@code multipartResolver}，DispatcherServlet 按此名查找。
     */
    @Bean("multipartResolver")
    public MultipartResolver multipartResolver() {
        return new StandardServletMultipartResolver();
    }

    @Override
    public Validator getValidator() {
        return validator();
    }
}
