package com.cmsteamwork.cms.contract;

import com.cmsteamwork.cms.security.AuthzWhitelist;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 权限白名单检查：{@link AuthzWhitelist} 里登记的每一条都必须是真实存在的路由。
 *
 * <p><b>为什么需要（实证）：</b>白名单按「HTTP 方法 + 精确路径」登记，这是刻意的设计
 * （{@code AuthzWhitelist} 的注释解释了为什么不用通配）。但精确登记有一个反向风险：
 * 路由改名或删除后，白名单里会留下**指向不存在路由的条目**。启动检查
 * {@code PermissionCoverageChecker} 只从「已注册的处理器」正向查白名单，
 * 查不到「白名单里有、处理器里没有」这一类——于是死条目可以一直留着，
 * 下次有人新建同路径的接口时会**默认免检**，恰好是这条设计想避免的事。
 *
 * <p>启动检查需要 Spring 容器；这条测试不需要，因此能在每次 {@code mvn test} 里跑。
 */
class AuthzWhitelistTest {

    private static final Path ROOT = Path.of(".").toAbsolutePath().normalize();

    /** {@code /api/public/**} 下的条目允许提前登记（见下方说明）。 */
    private static final String PRE_REGISTERED_PREFIX = "/api/public/";

    @Test
    @DisplayName("AuthzWhitelist 登记的每条例外都必须对应一个真实路由，或已声明为提前登记")
    void everyWhitelistedRouteExists() {
        Set<String> implemented = new TreeSet<>();
        for (MvcRouteScanner.Route route : MvcRouteScanner.scan(ROOT)) {
            implemented.add(route.httpMethod + " " + route.path);
        }
        assertTrue(!implemented.isEmpty(),
                "扫描不到任何 @RestController 路由——扫描器本身可能失效，请先检查 MvcRouteScanner");

        // 白名单按精确路径登记；比对时两边都归一化路径变量名（{id} 与 {mediaId} 等价）。
        // 源码扫描出的路径已经归一化，这里把白名单条目同样处理。
        Set<String> missing = new TreeSet<>();
        int checked = 0;
        for (String candidate : whitelistCandidates()) {
            checked++;
            String[] parts = candidate.split(" ", 2);
            String key = parts[0] + " " + MvcRouteScanner.normalizePath(parts[1]);
            if (implemented.contains(key)) {
                continue;
            }
            // 提前登记是仓库已有的约定：AuthzWhitelist 注释写明「后两条是 #30 / #31 的公开读接口，
            // 由 A 落地后生效——现在就登记，是为了让 A 不必再改本类」。只对 /api/public/** 放行，
            // 其余路径仍必须真实存在；A 合入后这两条会自然纳入严格比对。
            if (parts[1].startsWith(PRE_REGISTERED_PREFIX)) {
                continue;
            }
            missing.add(parts[0] + " " + parts[1] + "  → 源码中不存在该路由");
        }

        assertTrue(checked > 0, "白名单一条都没读到——反射逻辑可能失效");
        assertEquals(Set.of(), missing, """
                AuthzWhitelist 里存在指向不存在路由的条目。
                路由改名 / 删除后必须同步清理白名单，否则该路径将来被新建时默认免检。
                若确属提前登记，请仅限 /api/public/** 并在本类注释里写明。

                %s
                """.formatted(String.join(System.lineSeparator(), missing)));
    }

    /**
     * 读出白名单三个清单的条目。它们都是私有静态字段，这里按字段名反射；
     * 字段改名会让本测试失败（这是有意的：改名必须同步更新本测试）。
     */
    private static Set<String> whitelistCandidates() {
        Set<String> candidates = new TreeSet<>();
        for (String fieldName : new String[]{"ANONYMOUS", "LOGIN_ONLY", "OPTIONAL_AUTH"}) {
            candidates.addAll(readRoutes(fieldName));
        }
        return candidates;
    }

    @SuppressWarnings("unchecked")
    private static Set<String> readRoutes(String fieldName) {
        try {
            var field = AuthzWhitelist.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            var values = (java.util.List<AuthzWhitelist.Route>) field.get(null);
            Set<String> routes = new TreeSet<>();
            for (AuthzWhitelist.Route route : values) {
                routes.add(route.method().name() + " " + route.pattern());
            }
            return routes;
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(
                    "无法读取 AuthzWhitelist." + fieldName + "（字段改名后需同步更新本测试）", ex);
        }
    }
}
