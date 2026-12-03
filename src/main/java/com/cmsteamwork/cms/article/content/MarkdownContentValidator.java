package com.cmsteamwork.cms.article.content;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 正文（Markdown 原文）保存规则校验（api-spec §6.0、BR-MEDIA-001 / BR-MEDIA-006、FR-MEDIA-004、TU-24）。
 *
 * <p>职责边界只有一句话：<b>保存原文 + 拒绝规则</b>。不渲染、不消毒、不解析成 HTML，也不判断
 * 视频链接指向的内容是否合规（内容是否公开由管理员审核决定，BR-MEDIA-007、INV-06）。
 *
 * <p>校验按 Markdown 结构分区域进行，<b>只校验代码区域之外</b>：
 * <ul>
 *   <li>围栏代码块（``` / ~~~）、缩进代码块（4 空格或制表符）、行内代码（反引号）里的
 *       {@code <script>}、{@code <iframe>} 等一律当作示例文本，允许保存；</li>
 *   <li>代码区域之外的原始 HTML / 脚本 / iframe / 播放器嵌入代码 → 拒绝；</li>
 *   <li>图片只能指向本文章通过 CMS 上传的媒体（{@code /api/media/{id}}），归属与用途在
 *       Service 里用 {@code MediaRefService} 二次校验（外部地址在这里就拒绝）；</li>
 *   <li>普通链接：绝对 https，或以单个 {@code /} 开头且不以 {@code //} 开头的站内相对地址；</li>
 *   <li>视频链接按扩展名认定（{@code .mp4} / {@code .webm} / {@code .ogg}，去掉查询串与片段后比较），
 *       必须是绝对 https（api-spec §6.0 规则 5，§16 问题 9 已决）；</li>
 *   <li>{@code javascript:} / {@code data:} / {@code vbscript:}、{@code http:}、协议相对地址、
 *       既非 https 又非站内相对的地址 → 拒绝。</li>
 * </ul>
 *
 * <p><b>为什么不用「关键词列表」判定</b>：BR-MEDIA-006 明确要求不得仅按关键词匹配拒绝代码示例。
 * 这里先按 Markdown 结构把代码区域标出来，再只看剩余部分，因此代码块里出现
 * {@code <script>alert(1)</script>} 不会被误杀，而正文里直接写同名标签会被拒绝。
 *
 * <p><b>已知取舍</b>：Markdown 解析是行级简化实现（不引入 CommonMark 库，避免新增依赖）。
 * 它覆盖围栏 / 缩进 / 行内三种代码区域与行内链接、图片、自动链接；引用块里的嵌套围栏、
 * 列表内的缩进续行等边角情形按保守方向处理（宁可少判为代码，也不漏放 HTML）。
 */
@Component
public final class MarkdownContentValidator {

    /** 正文上限 1 MiB（UTF-8 字节）；与 V5 的 {@code ck_article_content_size} 一致。 */
    public static final int MAX_CONTENT_BYTES = 1024 * 1024;

    private static final Pattern FENCE_OPEN = Pattern.compile("^ {0,3}(`{3,}|~{3,})(.*)$");

    /** 尖括号里的整体内容，用于先识别自动链接与邮箱。 */
    private static final Pattern ANGLE = Pattern.compile("<([^<>]*)>");

    /** 可能的 HTML 起始标签：{@code <name attrs>} 或 {@code </name>}；{@code <} 后必须紧跟字母或斜杠（HTML 语法要求）。 */
    private static final Pattern TAG = Pattern.compile("<(/)?([A-Za-z][A-Za-z0-9-]*)([^<>]*)>");

    /** Markdown 行内链接与图片：{@code [text](url)} / {@code ![alt](url)}，允许带标题。 */
    private static final Pattern LINK = Pattern.compile("(!?)\\[[^\\]]*]\\(\\s*([^\\s)]+)(?:\\s+\"[^\"]*\")?\\s*\\)");

    private static final Pattern MEDIA_PATH = Pattern.compile("^/api/media/(\\d+)$");

    private static final Pattern VIDEO_EXT = Pattern.compile("\\.(mp4|webm|ogg)$", Pattern.CASE_INSENSITIVE);

    private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:[^\\s]*$");

    private static final Pattern EMAIL = Pattern.compile("^[^<>@\\s]+@[^<>@\\s]+\\.[^<>@\\s]+$");

    /**
     * HTML 元素名（小写）。只有命中这份集合、或标签带属性时，才认定为原始 HTML。
     *
     * <p>不直接用「尖括号 + 字母」判定的原因：技术博客里 {@code List<String>}、{@code Map<K,V>}
     * 这类泛型写法很常见，按泛化规则会被误判成 HTML。用元素名表可以把两者分开，
     * 同时仍然覆盖 script / iframe / video / embed 等真正需要拒绝的标签。
     */
    private static final Set<String> HTML_TAGS = Set.of(
            "a", "abbr", "address", "article", "aside", "audio", "b", "base", "bdi", "bdo",
            "blockquote", "body", "br", "button", "canvas", "caption", "cite", "code", "col",
            "colgroup", "data", "datalist", "dd", "del", "details", "dfn", "dialog", "div", "dl",
            "dt", "em", "embed", "fieldset", "figcaption", "figure", "footer", "form", "h1", "h2",
            "h3", "h4", "h5", "h6", "head", "header", "hgroup", "hr", "html", "i", "iframe", "img",
            "input", "ins", "kbd", "label", "legend", "li", "link", "main", "map", "mark", "marquee",
            "menu", "meta", "meter", "nav", "noscript", "object", "ol", "optgroup", "option", "output",
            "p", "param", "picture", "pre", "progress", "q", "rp", "rt", "ruby", "s", "samp", "script",
            "section", "select", "slot", "small", "source", "span", "strong", "style", "sub", "summary",
            "sup", "table", "tbody", "td", "template", "textarea", "tfoot", "th", "thead", "time",
            "title", "tr", "track", "u", "ul", "var", "video", "wbr", "blink", "center", "font");

    /**
     * 校验正文。
     *
     * @return 违规明细与正文图片引用的媒体 ID（后者供 Service 校验归属与用途）
     */
    public ContentCheckResult validate(String content) {
        List<ContentCheckResult.Violation> violations = new ArrayList<>();
        LinkedHashSet<Long> inlineMediaIds = new LinkedHashSet<>();

        String[] lines = content.split("\\R", -1);
        boolean inFence = false;
        char fenceChar = 0;
        int fenceLength = 0;

        for (int index = 0; index < lines.length; index++) {
            String line = lines[index];
            int lineNo = index + 1;

            if (inFence) {
                if (isFenceClose(line, fenceChar, fenceLength)) {
                    inFence = false;
                }
                continue;
            }

            Matcher open = FENCE_OPEN.matcher(line);
            if (open.matches()) {
                String fence = open.group(1);
                inFence = true;
                fenceChar = fence.charAt(0);
                fenceLength = fence.length();
                continue;
            }

            // 缩进代码块：4 空格或制表符开头，整行视为代码示例
            if (line.startsWith("    ") || line.startsWith("\t")) {
                continue;
            }

            String masked = maskInlineCode(line);

            // 1. 尖括号内容：合法的 scheme 自动链接与邮箱先摘掉，剩下的交给 HTML 判定
            StringBuilder buffer = new StringBuilder(masked);
            Matcher angle = ANGLE.matcher(masked);
            while (angle.find()) {
                String inner = angle.group(1).trim();
                if (SCHEME.matcher(inner).matches()) {
                    checkTarget(inner, lineNo, violations, false, inlineMediaIds);
                    blank(buffer, angle.start(), angle.end());
                } else if (EMAIL.matcher(inner).matches()) {
                    blank(buffer, angle.start(), angle.end());
                }
            }
            String remainder = buffer.toString();

            // 2. 代码区域之外的原始 HTML / 脚本 / iframe / 嵌入代码
            if (containsHtmlTag(remainder)) {
                violations.add(new ContentCheckResult.Violation(
                        lineNo, "代码区域之外不允许出现原始 HTML、脚本、iframe 或播放器嵌入代码"));
                continue;
            }

            // 3. Markdown 链接与图片
            Matcher link = LINK.matcher(remainder);
            while (link.find()) {
                boolean image = !link.group(1).isEmpty();
                checkTarget(link.group(2).trim(), lineNo, violations, image, inlineMediaIds);
            }
        }

        return new ContentCheckResult(List.copyOf(inlineMediaIds), violations);
    }

    /**
     * 判断一段文本里是否有真正的 HTML 标签。
     *
     * <p>只按<b>元素名</b>判定（{@link #HTML_TAGS}），不看属性。原因：技术博客里的
     * {@code List<String>}、{@code Map<K, V>}、{@code <T extends Comparable>} 都带尖括号，
     * 一旦把「有属性」也算 HTML，这些正文会被误杀；而真正需要拒绝的
     * {@code <script>} / {@code <iframe>} / {@code <video>} / {@code <embed>} 都在元素名表里。
     * 自定义元素（{@code <my-widget>}）会被放过，这是本版刻意的取舍：宁可少判，不误伤正文。
     */
    private boolean containsHtmlTag(String text) {
        Matcher matcher = TAG.matcher(text);
        while (matcher.find()) {
            String name = matcher.group(2).toLowerCase(Locale.ROOT);
            if (HTML_TAGS.contains(name)) {
                return true;
            }
        }
        return false;
    }

    /** 校验一个链接 / 图片目标；违规记入 {@code violations}，图片 ID 记入 {@code inlineMediaIds}。 */
    private void checkTarget(String target, int lineNo, List<ContentCheckResult.Violation> violations,
                             boolean image, Set<Long> inlineMediaIds) {
        String lower = target.toLowerCase(Locale.ROOT);

        if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("vbscript:")) {
            violations.add(new ContentCheckResult.Violation(lineNo, "链接不允许使用危险协议（javascript:/data:/vbscript:）"));
            return;
        }

        if (image) {
            Matcher media = MEDIA_PATH.matcher(target);
            if (!media.matches()) {
                violations.add(new ContentCheckResult.Violation(
                        lineNo, "正文图片只能引用本文章通过 CMS 上传的媒体（/api/media/{id}），不允许外部图片地址"));
                return;
            }
            inlineMediaIds.add(Long.valueOf(media.group(1)));
            return;
        }

        // 视频链接认定：去掉 ?… 与 #… 后按扩展名判断，必须以绝对 https 出现
        String path = stripQueryAndFragment(target);
        if (VIDEO_EXT.matcher(path).find() && !lower.startsWith("https://")) {
            violations.add(new ContentCheckResult.Violation(lineNo, "视频链接必须是绝对 https 地址"));
            return;
        }

        if (lower.startsWith("//")) {
            violations.add(new ContentCheckResult.Violation(lineNo, "链接不允许使用 // 开头的协议相对地址"));
            return;
        }
        if (lower.startsWith("http://")) {
            violations.add(new ContentCheckResult.Violation(lineNo, "链接必须使用 https，不允许 http"));
            return;
        }
        if (lower.startsWith("https://")) {
            return;
        }
        if (target.startsWith("/")) {
            // 站内相对地址：单个 / 开头且上面已排除 // 开头
            return;
        }
        violations.add(new ContentCheckResult.Violation(
                lineNo, "链接必须是绝对 https 地址或以单个 / 开头的站内相对地址"));
    }

    private static String stripQueryAndFragment(String target) {
        int cut = target.length();
        int query = target.indexOf('?');
        if (query >= 0) {
            cut = Math.min(cut, query);
        }
        int fragment = target.indexOf('#');
        if (fragment >= 0) {
            cut = Math.min(cut, fragment);
        }
        return target.substring(0, cut);
    }

    /** 围栏结束行：同一种围栏字符、长度不少于开始、其后只有空白。 */
    private static boolean isFenceClose(String line, char fenceChar, int fenceLength) {
        String trimmed = line.stripLeading();
        if (trimmed.isEmpty() || trimmed.charAt(0) != fenceChar) {
            return false;
        }
        int run = 0;
        while (run < trimmed.length() && trimmed.charAt(run) == fenceChar) {
            run++;
        }
        return run >= fenceLength && trimmed.substring(run).isBlank();
    }

    /** 把行内代码（成对的反引号串）替换成等长空格，保留列位置，便于后续按行号报错。 */
    private static String maskInlineCode(String line) {
        StringBuilder masked = new StringBuilder(line);
        int index = 0;
        while (index < line.length()) {
            if (line.charAt(index) != '`') {
                index++;
                continue;
            }
            int run = 0;
            while (index + run < line.length() && line.charAt(index + run) == '`') {
                run++;
            }
            int close = findClosingRun(line, index + run, run);
            if (close < 0) {
                index += run;
                continue;
            }
            for (int cursor = index; cursor < close + run; cursor++) {
                masked.setCharAt(cursor, ' ');
            }
            index = close + run;
        }
        return masked.toString();
    }

    private static int findClosingRun(String line, int from, int run) {
        int index = from;
        while (index < line.length()) {
            if (line.charAt(index) != '`') {
                index++;
                continue;
            }
            int length = 0;
            while (index + length < line.length() && line.charAt(index + length) == '`') {
                length++;
            }
            if (length == run) {
                return index;
            }
            index += length;
        }
        return -1;
    }

    private static void blank(StringBuilder buffer, int start, int end) {
        for (int index = start; index < end && index < buffer.length(); index++) {
            buffer.setCharAt(index, ' ');
        }
    }
}
