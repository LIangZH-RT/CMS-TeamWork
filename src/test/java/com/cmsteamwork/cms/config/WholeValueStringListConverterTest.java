package com.cmsteamwork.cms.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.format.support.DefaultFormattingConversionService;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.support.ConfigurableWebBindingInitializer;
import org.springframework.web.bind.support.DefaultDataBinderFactory;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.method.annotation.RequestParamMethodArgumentResolver;

import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 查询参数绑定：{@code sort=字段,方向} 必须作为<b>一个</b>值到达解析器（api-spec §4.1、BR-SEARCH-007）。
 *
 * <p><b>这条测试防的是什么：</b>Spring 默认的 {@code StringToCollectionConverter} 会把
 * {@code ?sort=updated_at,desc} 拆成 {@code ["updated_at", "desc"]}，而 {@code ArticleFilter} /
 * {@code PublicArticleQuery} / {@code SortParser} 要求每项都带逗号方向，于是每个列表页
 * 都返回 {@code 400 40018}。这个错误在契约 mock 上完全不出现（mock 自己切分），
 * 只有切到真实后端才暴露，且表现为「页面整页加载失败」而不是一条参数错误提示。
 *
 * <p>不启动容器：直接调用 MVC 真正使用的
 * {@link RequestParamMethodArgumentResolver} 与相同的转换服务装配
 * （{@link WebMvcConfig#addFormatters} 注册的转换器），只把 servlet 请求换成代理。
 */
class WholeValueStringListConverterTest {

    @SuppressWarnings("unused")
    private void endpoint(@RequestParam(name = "sort", required = false) List<String> sort) {
    }

    @Test
    @DisplayName("单个 sort=updated_at,desc 绑定成一项，不被逗号拆开")
    void singleSortValueKeepsComma() throws Exception {
        assertEquals(List.of("updated_at,desc"), bind(new String[]{"updated_at,desc"}));
    }

    @Test
    @DisplayName("重复传参 sort=title,asc&sort=updated_at,desc 仍是两项（契约的多字段排序）")
    void repeatedSortValuesStaySeparate() throws Exception {
        assertEquals(List.of("title,asc", "updated_at,desc"),
                bind(new String[]{"title,asc", "updated_at,desc"}));
    }

    @Test
    @DisplayName("空值 ?sort= 与改前一致：空列表，由各解析器按「未传」处理")
    void emptyValueStaysEmptyList() throws Exception {
        // 若这里变成 [""]，?status= 会从「忽略」变成 400（ArticleFilter 对空串状态码报错）
        assertEquals(List.of(), bind(new String[]{""}));
    }

    /** 用 MVC 真实解析器绑定 {@code @RequestParam List<String>}；conversion service 由 {@link WebMvcConfig} 装配。 */
    private static List<String> bind(String[] rawValues) throws Exception {
        // 直接走生产代码的注册入口：addFormatters 删掉时这条测试必须失败
        var conversionService = new DefaultFormattingConversionService();
        new WebMvcConfig(null, null, null, null).addFormatters(conversionService);

        var initializer = new ConfigurableWebBindingInitializer();
        initializer.setConversionService(conversionService);
        var binderFactory = new DefaultDataBinderFactory(initializer);

        Method method = WholeValueStringListConverterTest.class.getDeclaredMethod("endpoint", List.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        Object bound = new RequestParamMethodArgumentResolver(false)
                .resolveArgument(parameter, null, servletRequest(Map.of("sort", rawValues)), binderFactory);
        if (!(bound instanceof List<?> values)) {
            throw new AssertionError("绑定结果不是 List：" + bound);
        }
        return (List<String>) values;
    }

    /** 只回答查询参数的最小 Servlet 请求（不引入 spring-test / servlet 容器）。 */
    private static ServletWebRequest servletRequest(Map<String, String[]> params) {
        HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(
                WholeValueStringListConverterTest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getParameterValues" -> params.get((String) args[0]);
                    case "getParameter" -> {
                        String[] v = params.get((String) args[0]);
                        yield v == null || v.length == 0 ? null : v[0];
                    }
                    case "getParameterMap" -> params;
                    case "getMethod" -> "GET";
                    case "getRequestURI" -> "/api/articles";
                    case "getContextPath", "getServletPath" -> "";
                    case "toString" -> "stubRequest";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> primitiveDefault(method.getReturnType());
                });
        return new ServletWebRequest(request);
    }

    private static Object primitiveDefault(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == long.class) return 0L;
        if (type == double.class) return 0d;
        if (type == float.class) return 0f;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        return 0;
    }
}
