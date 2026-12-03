package com.cmsteamwork.cms.contract;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 从源码里静态提取 Spring MVC 的接口映射（测试用，不参与运行时）。
 *
 * <p><b>为什么用源码扫描而不是启动容器：</b>本项目在 M5 之前不引入 Testcontainers 与
 * 容器级测试（team-division.md §3.7），而契约检查的价值恰恰在于「每次提交都跑」。
 * 启动 {@code AnnotationConfigWebApplicationContext} 需要数据库连接与 Flyway，
 * 在任意开发机 / CI 上都会因为环境而失败，那就没人跑了。静态扫描没有这个代价。
 *
 * <p>扫描识别三种写法（本仓库实际出现的全部形态）：
 * <ul>
 *   <li>类级 {@code @RequestMapping("/api/auth")} + 方法级 {@code @GetMapping("/csrf")}；</li>
 *   <li>方法级完整路径 {@code @PostMapping("/api/articles/{id}/media")}；</li>
 *   <li>类级 {@code @RequestMapping} + 方法级无路径（{@code @GetMapping}）。</li>
 * </ul>
 * 路径变量统一归一化：{@code {id}} 与 {@code {media_id}} 在比对时视为同一形状
 * （见 {@link #normalizePath(String)}），因为参数名是各接口私有的，契约关心的是位置。
 */
final class MvcRouteScanner {

    /** {@code @Get/Post/Put/Delete/Patch/Request}Mapping 的类与方法级标注。 */
    private static final Pattern MAPPING = Pattern.compile(
            "@(Get|Post|Put|Delete|Patch|Request)Mapping(?:\\(([^)]*)\\))?");

    /** 标注里第一个字符串字面量，可能就是路径。 */
    private static final Pattern STRING_LITERAL = Pattern.compile("\"([^\"]*)\"");

    /** 方法级与类级映射的组合以「类」为单位，声明顺序无关。 */
    static final class Route implements Comparable<Route> {

        final String httpMethod;
        final String path;
        final String source;

        Route(String httpMethod, String path, String source) {
            this.httpMethod = httpMethod;
            this.path = path;
            this.source = source;
        }

        @Override
        public int compareTo(Route other) {
            int byPath = path.compareTo(other.path);
            return byPath != 0 ? byPath : httpMethod.compareTo(other.httpMethod);
        }

        @Override
        public String toString() {
            return httpMethod + " " + path + "  (" + source + ")";
        }
    }

    private MvcRouteScanner() {
    }

    /** 扫描 {@code src/main/java} 下全部 {@code .java}。 */
    static List<Route> scan(Path projectRoot) {
        Path sourceRoot = projectRoot.resolve("src/main/java");
        List<Path> files;
        try (Stream<Path> stream = Files.walk(sourceRoot)) {
            files = stream.filter(p -> p.toString().endsWith(".java")).toList();
        } catch (IOException ex) {
            throw new UncheckedIOException("无法遍历源码目录：" + sourceRoot, ex);
        }
        List<Route> routes = new ArrayList<>();
        for (Path file : files.stream().sorted(Comparator.naturalOrder()).toList()) {
            routes.addAll(scanFile(file, projectRoot));
        }
        routes.sort(Comparator.naturalOrder());
        return routes;
    }

    private static List<Route> scanFile(Path file, Path projectRoot) {
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("无法读取源码：" + file, ex);
        }
        // 只认 Controller：健康检查与业务接口都在 @RestController 下，
        // 只有它们是真正对外的 HTTP 端点。
        if (!text.contains("@RestController") && !text.contains("@Controller")) {
            return List.of();
        }
        String relative = projectRoot.relativize(file).toString().replace('\\', '/');
        String classPrefix = classLevelPrefix(text);

        List<Route> routes = new ArrayList<>();
        Matcher matcher = MAPPING.matcher(text);
        while (matcher.find()) {
            String verb = verbOf(matcher.group(1));
            String args = matcher.group(2) == null ? "" : matcher.group(2);
            String path = firstStringLiteral(args);

            // 类级 @RequestMapping("/api/auth")：只是前缀，本身不是端点。
            // 它的作用已在 classLevelPrefix 里读过，这里跳过。
            if ("REQUEST".equals(verb) && path.startsWith("/")) {
                continue;
            }

            String full = path.startsWith("/api/") || path.equals("/api")
                    ? path
                    : join(classPrefix, path);
            if (full.isEmpty()) {
                continue;
            }
            routes.add(new Route(verb, normalizePath(full), relative + "  " + matcher.group()));
        }
        return routes;
    }

    /** 类级 {@code @RequestMapping("/api/auth")} 的前缀；没有则空串。 */
    private static String classLevelPrefix(String text) {
        Matcher matcher = MAPPING.matcher(text);
        while (matcher.find()) {
            String verb = verbOf(matcher.group(1));
            if (!"REQUEST".equals(verb)) {
                // 按源码顺序，第一个出现的非 RequestMapping 标注通常是方法级；
                // 类级前缀已在它之前取到（或本来就为空）。
                return "";
            }
            String args = matcher.group(2) == null ? "" : matcher.group(2);
            String literal = firstStringLiteral(args);
            if (literal.startsWith("/")) {
                return literal;
            }
        }
        return "";
    }

    private static String verbOf(String annotationName) {
        return switch (annotationName) {
            case "Get" -> "GET";
            case "Post" -> "POST";
            case "Put" -> "PUT";
            case "Delete" -> "DELETE";
            case "Patch" -> "PATCH";
            default -> "REQUEST";
        };
    }

    private static String firstStringLiteral(String args) {
        Matcher matcher = STRING_LITERAL.matcher(args);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static String join(String prefix, String path) {
        if (prefix.isEmpty()) {
            return path;
        }
        if (path.isEmpty()) {
            return prefix;
        }
        return prefix.endsWith("/") || path.startsWith("/") ? prefix + path : prefix + "/" + path;
    }

    /**
     * 归一化路径：把 {@code {id}}、{@code {media_id}}、{@code ${...}} 统一成 {@code {}}。
     *
     * <p>契约关心的是「第几段是路径变量」，不是变量叫什么名字。openapi.yaml 用
     * {@code {id}}，代码里可能写 {@code {mediaId}}，两者是同一条路由。
     */
    static String normalizePath(String path) {
        return path.replaceAll("\\{[^/}]+}", "{}");
    }

    /** 便于失败信息按接口分组。 */
    static Set<String> normalizeAll(List<Route> routes) {
        Set<String> result = new LinkedHashSet<>();
        for (Route route : routes) {
            result.add(route.httpMethod + " " + route.path);
        }
        return result;
    }
}
