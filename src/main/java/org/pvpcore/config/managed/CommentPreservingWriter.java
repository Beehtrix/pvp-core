package org.pvpcore.config.managed;

import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Applies the difference between two node trees to the original text, changing only the lines
 * that need to change. Comments, blank lines, quoting and ordering of untouched lines survive.
 *
 * Order of operations: remove keys that disappeared, rewrite values that changed, then add
 * keys that appeared (borrowing their comment lines from the bundled template). The result is
 * parsed back and compared with the intended tree. Any mismatch throws, and nothing is written.
 */
final class CommentPreservingWriter {

    private static final Set<String> RESERVED =
            Set.of("true", "false", "null", "yes", "no", "on", "off", "~");
    private static final Pattern PLAIN = Pattern.compile("[A-Za-z_][A-Za-z0-9_./-]*");

    private CommentPreservingWriter() {
    }

    static String patch(String original, ConfigurationNode before, ConfigurationNode after,
                        String templateText) throws IOException {
        Map<String, Object> oldLeaves = ConfigTree.leaves(before);
        Map<String, Object> newLeaves = ConfigTree.leaves(after);
        YamlLines template = YamlLines.index(templateText);
        String text = original.replace("\r\n", "\n");

        for (String key : oldLeaves.keySet()) {
            if (!newLeaves.containsKey(key)) {
                text = removeLeaf(text, key, newLeaves);
            }
        }
        for (Map.Entry<String, Object> leaf : newLeaves.entrySet()) {
            if (oldLeaves.containsKey(leaf.getKey())
                    && !Objects.equals(oldLeaves.get(leaf.getKey()), leaf.getValue())) {
                text = setLeaf(text, leaf.getKey(), leaf.getValue());
            }
        }
        for (Map.Entry<String, Object> leaf : newLeaves.entrySet()) {
            if (!oldLeaves.containsKey(leaf.getKey())) {
                text = addLeaf(text, leaf.getKey(), leaf.getValue(), template);
            }
        }

        Map<String, Object> written = ConfigTree.leaves(ConfigDocumentIO.parseText(text));
        if (!written.equals(newLeaves)) {
            throw new IllegalStateException("patched text does not match the intended values, "
                    + "nothing was written; differing keys: " + differing(written, newLeaves));
        }
        return text;
    }

    // ------------------------------------------------------------------ operations

    private static String removeLeaf(String text, String key, Map<String, Object> newLeaves) {
        List<String> path = ConfigTree.split(key);
        String result = deleteLines(text, path);
        // A mapping left without children is removed too, unless the new tree keeps it as {}.
        for (int depth = path.size() - 1; depth >= 1; depth--) {
            List<String> parent = path.subList(0, depth);
            String parentKey = ConfigTree.join(parent);
            YamlLines.Entry entry = YamlLines.index(result).byKey.get(parentKey);
            if (entry == null || entry.hasChildren || entry.inlineValue()) {
                break;
            }
            if (newLeaves.get(parentKey) == ConfigTree.EmptyMap.INSTANCE) {
                return setLeaf(result, parentKey, ConfigTree.EmptyMap.INSTANCE);
            }
            // Keep the section in place when the new tree still has children under it;
            // deleting it now would make the later add append it at the end with a second comment.
            boolean stillUsed = newLeaves.keySet().stream()
                    .anyMatch(k -> k.startsWith(parentKey + ConfigTree.SEP));
            if (stillUsed) {
                break;
            }
            result = deleteLines(result, parent);
        }
        return result;
    }

    private static String deleteLines(String text, List<String> path) {
        YamlLines idx = YamlLines.index(text);
        YamlLines.Entry entry = idx.require(ConfigTree.join(path));
        List<String> out = new ArrayList<>(idx.lines);
        out.subList(entry.keyLine, entry.endLine).clear();
        return String.join("\n", out);
    }

    private static String setLeaf(String text, String key, Object value) {
        YamlLines idx = YamlLines.index(text);
        YamlLines.Entry entry = idx.require(key);
        List<String> out = new ArrayList<>(idx.lines);
        String head = out.get(entry.keyLine).substring(0, entry.colon + 1);
        out.subList(entry.keyLine + 1, entry.endLine).clear();
        out.remove(entry.keyLine);
        out.addAll(entry.keyLine, valueLines(head, entry.comment, entry.indent, value, idx.unit,
                entry.itemTexts, entry.itemComments));
        return String.join("\n", out);
    }

    private static String addLeaf(String text, String key, Object value, YamlLines template) {
        List<String> path = ConfigTree.split(key);
        YamlLines idx = YamlLines.index(text);

        // The key line may exist while the tree diff cannot see it (an explicit empty value
        // such as "enabled:"). Rewrite that line instead of appending a duplicate key.
        if (idx.byKey.containsKey(key)) {
            return setLeaf(text, key, value);
        }

        int anchorDepth = 0;
        YamlLines.Entry anchor = null;
        for (int k = path.size() - 1; k >= 1; k--) {
            YamlLines.Entry found = idx.byKey.get(ConfigTree.join(path.subList(0, k)));
            if (found != null) {
                anchor = found;
                anchorDepth = k;
                break;
            }
        }
        if (anchor != null && anchor.inlineValue()) {
            text = reopenIfInline(text, ConfigTree.join(path.subList(0, anchorDepth)));
            idx = YamlLines.index(text);
            anchor = idx.byKey.get(ConfigTree.join(path.subList(0, anchorDepth)));
        }

        int unit = idx.unit;
        int base = anchor == null ? 0 : anchor.indent + unit;
        int insertAt = anchor == null ? trailingIndex(idx.lines) : anchor.endLine;

        List<String> add = new ArrayList<>();
        int level = 0;
        for (int k = anchorDepth; k < path.size() - 1; k++) {
            int indent = base + level * unit;
            add.addAll(commentLines(template, path.subList(0, k + 1), indent));
            add.add(" ".repeat(indent) + keyText(path.get(k)) + ":");
            level++;
        }
        int leafIndent = base + level * unit;
        String leafKey = path.get(path.size() - 1);
        add.addAll(commentLines(template, path, leafIndent));
        add.addAll(valueLines(" ".repeat(leafIndent) + keyText(leafKey) + ":", "",
                leafIndent, value, unit));

        List<String> out = new ArrayList<>(idx.lines);
        out.addAll(insertAt, add);
        return String.join("\n", out);
    }

    /** Turns "key: {}" into a block header so children can be added beneath it. */
    private static String reopenIfInline(String text, String key) {
        YamlLines idx = YamlLines.index(text);
        YamlLines.Entry entry = idx.require(key);
        if (!entry.inlineValue()) {
            return text;
        }
        if (!entry.inlineText.equals("{}")) {
            throw new YamlLines.Unsupported("cannot add keys under " + key.replace(ConfigTree.SEP, ".")
                    + " because its value is " + entry.inlineText);
        }
        List<String> out = new ArrayList<>(idx.lines);
        out.set(entry.keyLine, out.get(entry.keyLine).substring(0, entry.colon + 1) + entry.comment);
        return String.join("\n", out);
    }

    // ------------------------------------------------------------------ rendering

    /**
     * Lines for one key and its value. {@code head} is the key text up to and including ':',
     * {@code comment} is kept on the key line when the value is a block.
     */
    static List<String> valueLines(String head, String comment, int indent, Object value, int unit) {
        return valueLines(head, comment, indent, value, unit, List.of(), List.of());
    }

    static List<String> valueLines(String head, String comment, int indent, Object value, int unit,
                                   List<String> oldItemTexts, List<String> oldItemComments) {
        if (value == ConfigTree.EmptyMap.INSTANCE) {
            return List.of(head + " {}" + comment);
        }
        if (value instanceof List<?> items) {
            if (items.isEmpty()) {
                return List.of(head + " []" + comment);
            }
            List<String> lines = new ArrayList<>();
            lines.add(head + comment);
            String pad = " ".repeat(indent + unit);
            // A trailing comment belongs to its item value, so it follows the item when the
            // list is reordered or other items change. Changed items lose their old comment.
            Map<String, java.util.ArrayDeque<String>> commentsByValue = new java.util.HashMap<>();
            for (int i = 0; i < oldItemTexts.size() && i < oldItemComments.size(); i++) {
                commentsByValue.computeIfAbsent(canonicalKey(oldItemTexts.get(i)), k -> new java.util.ArrayDeque<>())
                        .add(oldItemComments.get(i));
            }
            for (Object item : items) {
                java.util.ArrayDeque<String> queue = commentsByValue.get(canonicalKey(item));
                String itemComment = queue == null || queue.isEmpty() ? "" : queue.poll();
                lines.add(pad + "- " + scalar(item) + itemComment);
            }
            return lines;
        }
        return List.of(head + " " + scalar(value) + comment);
    }

    /** Matches a rendered item to its old text regardless of quoting or number format. */
    private static String canonicalKey(Object item) {
        if (item instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        if (item instanceof Boolean || item instanceof Number) {
            return String.valueOf(item);
        }
        String text = YamlLines.unquote(String.valueOf(item).strip());
        try {
            return new BigDecimal(text).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException notNumeric) {
            return text;
        }
    }

    static String scalar(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        if (value instanceof Boolean || value instanceof Number) {
            return String.valueOf(value);
        }
        String text = String.valueOf(value);
        boolean plain = PLAIN.matcher(text).matches() && !RESERVED.contains(text.toLowerCase(Locale.ROOT));
        return plain ? text : doubleQuoted(text);
    }

    private static String keyText(String key) {
        return PLAIN.matcher(key).matches() ? key : doubleQuoted(key);
    }

    private static String doubleQuoted(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** Comment lines directly above a key in the bundled template, re-indented to {@code indent}. */
    private static List<String> commentLines(YamlLines template, List<String> path, int indent) {
        YamlLines.Entry entry = template.byKey.get(ConfigTree.join(path));
        if (entry == null || entry.leadingStart == entry.keyLine) {
            return List.of();
        }
        String pad = " ".repeat(indent);
        List<String> out = new ArrayList<>();
        for (int i = entry.leadingStart; i < entry.keyLine; i++) {
            out.add(pad + template.lines.get(i).strip());
        }
        return out;
    }

    /** Insertion point for root-level additions: before the file's final newline, if there is one. */
    private static int trailingIndex(List<String> lines) {
        return lines.get(lines.size() - 1).isEmpty() ? lines.size() - 1 : lines.size();
    }

    private static String differing(Map<String, Object> a, Map<String, Object> b) {
        Set<String> keys = new TreeSet<>();
        keys.addAll(a.keySet());
        keys.addAll(b.keySet());
        List<String> diff = new ArrayList<>();
        for (String key : keys) {
            if (!Objects.equals(a.get(key), b.get(key))) {
                diff.add(key.replace(ConfigTree.SEP, "."));
            }
        }
        if (diff.size() > 5) {
            return diff.subList(0, 5) + " (+" + (diff.size() - 5) + " more)";
        }
        return diff.toString();
    }
}
