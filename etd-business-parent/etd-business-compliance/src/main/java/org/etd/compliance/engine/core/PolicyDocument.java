package org.etd.compliance.engine.core;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Parser;

/** 仅处理授权来源的静态正文，动态空壳、挑战页和错误响应不能覆盖基线。 */
public final class PolicyDocument {
    private static final int MIN_TEXT_LENGTH = 100;
    private static final String GITHUB = "GITHUB_RAW";
    private static final Set<String> FEEDS = Set.of("COMMUNITY_RSS", "OFFICIAL_RSS");
    private static final Pattern ERROR_TITLE = Pattern.compile(
            "(?i)not found|access denied|^error\\b|just a moment|^sign in|^log in|captcha|forbidden|^404|^403|页面不存在");
    private static final Pattern UPDATE_LINE = Pattern.compile(
            "(?i)^(?:last (?:updated|modified|reviewed)|最后更新|更新时间)[:： ]+.{1,45}$");

    private PolicyDocument() {
    }

    /** 忽略锚点和尾斜杠，保留查询参数。Apple 名单在 SDK 库和政策库中仅大小写不同。 */
    public static boolean sameDocument(String first, String second) {
        URI a = URI.create(first);
        URI b = URI.create(second);
        if (!a.isAbsolute() || !b.isAbsolute() || !origin(a).equalsIgnoreCase(origin(b))) {
            return false;
        }
        String left = a.getRawPath().replaceFirst("/$", "");
        String right = b.getRawPath().replaceFirst("/$", "");
        if ("developer.apple.com".equalsIgnoreCase(a.getHost())
                && "/support/third-party-SDK-requirements".equalsIgnoreCase(left)) {
            left = left.toLowerCase(Locale.ROOT);
            right = right.toLowerCase(Locale.ROOT);
        }
        return left.equals(right) && Objects.equals(a.getRawQuery(), b.getRawQuery());
    }

    private static String origin(URI uri) {
        return uri.getScheme() + "://" + uri.getRawAuthority();
    }

    /** 从来源类型选择提取方式。错误页或缺少有效正文时拒绝整次采样。 */
    public static String extract(String type, String raw, String expectedTitle) {
        String body = raw.strip();
        if (GITHUB.equals(type)) {
            if (!body.startsWith("{") && !body.startsWith("[")) {
                throw new IllegalArgumentException("未取得预期的 JSON 内容");
            }
            return body;
        }
        if (FEEDS.contains(type)) {
            Document feed = Jsoup.parse(body, "", Parser.xmlParser());
            if (feed.selectFirst("rss, feed") == null || feed.selectFirst("item, entry") == null) {
                throw new IllegalArgumentException("未取得有效订阅条目");
            }
            return String.join("\n", feed.select("entry, item").eachText());
        }
        return extractHtml(body, expectedTitle);
    }

    private static String extractHtml(String body, String expectedTitle) {
        Document page = Jsoup.parse(body);
        if (page.title().isBlank() || ERROR_TITLE.matcher(page.title()).find()) {
            throw new IllegalArgumentException("页面标题异常，请核实来源身份");
        }
        if (expectedTitle != null && !page.title().toLowerCase(Locale.ROOT).contains(expectedTitle.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("页面标题与授权文档不一致，请人工核实");
        }
        page.select("nav, footer, aside, script, style, template, noscript, svg, form, [role=navigation], "
                + "[hidden], .breadcrumb, .breadcrumbs, .last-updated, .devsite-article-meta").remove();
        Element main = page.selectFirst("main, [role=main], article, .article-container, .devsite-article-body");
        String text = extractLines(main == null ? page.body() : main);
        if (text.length() < MIN_TEXT_LENGTH || text.contains("requires JavaScript")
                || text.contains("Enable JavaScript to view") || text.contains("Verify you are human")) {
            throw new IllegalArgumentException("正文不足、动态页面或人机验证，请人工核实");
        }
        return text;
    }

    private static String extractLines(Element root) {
        for (Element element : root.getAllElements()) {
            for (TextNode node : element.textNodes()) {
                node.text(node.getWholeText().replaceAll("[\\s\\u00a0]+", " "));
            }
        }
        for (Element element : root.select("h1,h2,h3,h4,h5,h6,p,li,tr,section,div,br,dt,dd")) {
            element.before("\n");
            element.after("\n");
        }
        StringBuilder result = new StringBuilder();
        for (String line : root.wholeText().split("\\n")) {
            String clean = line.replaceAll("\\s+", " ").strip();
            if (!clean.isBlank() && !UPDATE_LINE.matcher(clean).matches()) {
                result.append(clean).append('\n');
            }
        }
        return result.toString().strip();
    }
}
