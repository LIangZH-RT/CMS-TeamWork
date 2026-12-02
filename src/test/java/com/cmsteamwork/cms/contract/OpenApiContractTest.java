package com.cmsteamwork.cms.contract;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 接口契约检查：{@code doc/api/openapi.yaml} 与源码里的 Spring MVC 映射必须一致。
 *
 * <p><b>为什么需要这条检查（实证）：</b>PR #13 的 {@code MediaView} 少了契约要求的
 * {@code download_url} / {@code linked} 两个字段，而 {@code openapi.yaml} 与
 * {@code api-spec.md} 两处都写对了——契约文档是对的，代码是错的，却没有任何东西发现它，
 * 躺了整整一个 PR 周期。原因是 openapi.yaml 不参与任何构建：它是纯并行文档，只能靠人读。
 *
 * <p>这条测试把「一次可以靠人读对齐」变成「每次 {@code mvn test} 自动对账」。
 *
 * <p><b>允许部分实现：</b>本仓库有大量接口尚未实现（B～H 的分工还在推进），
 * 因此检查是<b>单向</b>的——源码里的每个路由必须在契约里存在，但契约里可以有多出来的未实现路由。
 * 方向搞反会让每个未开工的模块都红灯，那就没人跑测试了。
 *
 * <p>契约里有、代码里没有的路由只在失败信息里提示，不判失败。
 */
class OpenApiContractTest {

    /** 仓库根：surefire 的工作目录是模块根，故 {@code "."}。 */
    private static final Path ROOT = Path.of(".").toAbsolutePath().normalize();

    @Test
    @DisplayName("源码里的每个 /api 路由都必须在 openapi.yaml 中声明")
    void everyImplementedRouteIsDeclaredInContract() {
        List<MvcRouteScanner.Route> implemented = MvcRouteScanner.scan(ROOT);
        assertTrue(!implemented.isEmpty(),
                "扫描不到任何 @RestController 路由——扫描器本身可能失效，请先检查 MvcRouteScanner");

        Set<String> contractRoutes = OpenApiReader.asSortedStrings(OpenApiReader.read(ROOT));

        Set<String> undeclared = new TreeSet<>();
        for (MvcRouteScanner.Route route : implemented) {
            if (!contractRoutes.contains(route.httpMethod + " " + route.path)) {
                undeclared.add(route.toString());
            }
        }

        // 反向信息：契约里声明的、尚未实现的路由——不判失败，附在消息里便于对照
        Set<String> implementedKeys = new LinkedHashSet<>();
        for (MvcRouteScanner.Route route : implemented) {
            implementedKeys.add(route.httpMethod + " " + route.path);
        }
        Set<String> notYetImplemented = new TreeSet<>();
        for (String declared : contractRoutes) {
            if (!implementedKeys.contains(declared)) {
                notYetImplemented.add(declared);
            }
        }

        String message = """
                以下路由已在源码中实现，但 doc/api/openapi.yaml 没有声明。
                接口契约与代码不一致：请同步 openapi.yaml 与 api-spec.md（AGENTS.md §6）。

                %s
                """.formatted(String.join(System.lineSeparator(), undeclared))
                + (notYetImplemented.isEmpty() ? "" : """

                ---- 供参考：契约已声明、尚未实现（不算失败）----
                %s
                """.formatted(String.join(System.lineSeparator(), notYetImplemented)));

        assertTrue(undeclared.isEmpty(), message);
    }
}
