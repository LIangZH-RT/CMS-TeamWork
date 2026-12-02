package com.cmsteamwork.cms.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 读取 {@code doc/api/openapi.yaml} 里声明的路由（测试用）。
 *
 * <p>只取 {@code paths} 下每个路径的 HTTP 方法，不解析 schema——本期契约检查的范围是
 * 「接口存在且方法一致」。字段级契约（{@code required} 列表）的自动对账需要反射 DTO，
 * 留到 M5 的接口测试，见 {@code doc/context/team-division.md} §3.4 的说明。
 */
final class OpenApiReader {

    /** OpenAPI 里表示 HTTP 操作的键；{@code parameters} 等不是操作。 */
    private static final Set<String> HTTP_METHODS =
            Set.of("get", "post", "put", "delete", "patch", "head", "options");

    private OpenApiReader() {
    }

    static final class ContractRoute {

        final String httpMethod;
        final String path;

        ContractRoute(String httpMethod, String path) {
            this.httpMethod = httpMethod;
            this.path = path;
        }

        @Override
        public String toString() {
            return httpMethod + " " + path;
        }
    }

    static Set<ContractRoute> read(Path projectRoot) {
        Path spec = projectRoot.resolve("doc/api/openapi.yaml");
        if (!Files.isRegularFile(spec)) {
            throw new IllegalStateException("找不到接口契约文件：" + spec);
        }
        JsonNode root;
        try {
            root = new ObjectMapper(new YAMLFactory()).readTree(Files.readString(spec));
        } catch (IOException ex) {
            throw new UncheckedIOException("无法解析 openapi.yaml：" + spec, ex);
        }
        JsonNode paths = root.get("paths");
        if (paths == null || !paths.isObject()) {
            throw new IllegalStateException("openapi.yaml 没有 paths 节点");
        }

        Set<ContractRoute> routes = new LinkedHashSet<>();
        Iterator<Map.Entry<String, JsonNode>> it = paths.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> entry = it.next();
            String declaredPath = entry.getKey();
            // 契约里的路径已经是规范形式；这里仍归一化一次，与源码扫描同口径
            String normalized = MvcRouteScanner.normalizePath(declaredPath);
            JsonNode operations = entry.getValue();
            for (Iterator<String> names = operations.fieldNames(); names.hasNext(); ) {
                String name = names.next();
                if (!HTTP_METHODS.contains(name)) {
                    continue;
                }
                routes.add(new ContractRoute(name.toUpperCase(), normalized));
            }
        }
        return routes;
    }

    /** 便于在失败信息里稳定排序输出。 */
    static Set<String> asSortedStrings(Set<ContractRoute> routes) {
        Set<String> result = new TreeSet<>();
        for (ContractRoute route : routes) {
            result.add(route.toString());
        }
        return result;
    }
}
