package org.etd.compliance.engine.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 以段落文本和重复次数识别增删；纯顺序变化保留前后范围，不构造二次方矩阵。
 * @param removed 原文被删除或替换的段落
 * @param added 新增或替换后的段落
 * @param sectionNumbers 差异所在小节的候选编号，包含前置标题
 */
public record PolicyDifference(List<String> removed, List<String> added, Set<String> sectionNumbers) {
    static final Pattern NUMBER = Pattern.compile("(?<![\\d.])\\d+(?:\\.\\d+)+(?!\\d|\\.\\d)");

    /** 对比完整规范化正文，按原文顺序输出。 */
    public static PolicyDifference compare(String before, String after) {
        List<String> oldLines = before.lines().toList();
        List<String> newLines = after.lines().toList();
        List<String> removed = subtract(oldLines, newLines);
        List<String> added = subtract(newLines, oldLines);
        if (removed.isEmpty() && added.isEmpty() && !oldLines.equals(newLines)) {
            removed = oldLines;
            added = newLines;
        }
        Set<String> sections = new LinkedHashSet<>();
        collectSections(oldLines, removed, sections);
        collectSections(newLines, added, sections);
        return new PolicyDifference(removed, added, sections);
    }

    /** 编号可能单独位于上一行。重复正文无法唯一归属时保留全部候选。 */
    private static void collectSections(List<String> lines, List<String> changes, Set<String> sections) {
        Set<String> changed = Set.copyOf(changes);
        String current = null;
        for (String line : lines) {
            Matcher marker = NUMBER.matcher(line);
            if (marker.lookingAt()) {
                current = marker.group();
            }
            if (current != null && changed.contains(line)) {
                sections.add(current);
            }
        }
    }

    private static List<String> subtract(List<String> lines, List<String> other) {
        Map<String, Integer> counts = new HashMap<>();
        for (String line : other) {
            counts.merge(line, 1, Integer::sum);
        }
        List<String> result = new ArrayList<>();
        for (String line : lines) {
            int count = counts.getOrDefault(line, 0);
            if (count > 0) {
                counts.put(line, count - 1);
            } else {
                result.add(line);
            }
        }
        return result;
    }
}
