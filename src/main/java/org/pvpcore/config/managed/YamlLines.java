package org.pvpcore.config.managed;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Line-level index of a block-style YAML document, covering only the subset that PvPCore's
 * managed files use. Anything outside that subset throws {@link Unsupported}, so a write is
 * refused rather than guessed at.
 */
final class YamlLines {

    /** The document uses syntax this patcher does not handle. Callers must not write. */
    static final class Unsupported extends RuntimeException {
        Unsupported(String message) {
            super(message);
        }
    }

    private static final Pattern KEY =
            Pattern.compile("^( *)(\"[^\"]*\"|'[^']*'|[^\\s#'\"\\-\\[{][^:]*?)\\s*:(.*)$");

    /** One mapping key and the lines it owns. Line indexes are zero-based. */
    static final class Entry {
        final List<String> path;
        final int keyLine;
        final int indent;
        /** First line of the comment block directly above the key, or keyLine when there is none. */
        final int leadingStart;
        /** Index of the ':' on the key line. */
        final int colon;
        final String keyRaw;
        /** Value text written on the key line, such as "true", "[]" or "{}". Empty for block values. */
        final String inlineText;
        /** Trailing comment including its leading whitespace, or "". */
        final String comment;
        int childIndent = -1;
        boolean hasChildren;
        /** Raw value text of each list item, in file order. */
        final List<String> itemTexts = new ArrayList<>();
        /** Trailing comment (with its leading whitespace) per list item, aligned with itemTexts. */
        final List<String> itemComments = new ArrayList<>();
        /** Exclusive. Covers children and list items, never trailing comments. */
        int endLine;
        int lastContent;

        Entry(List<String> path, int keyLine, int indent, int leadingStart, int colon,
              String keyRaw, String inlineText, String comment) {
            this.path = path;
            this.keyLine = keyLine;
            this.indent = indent;
            this.leadingStart = leadingStart;
            this.colon = colon;
            this.keyRaw = keyRaw;
            this.inlineText = inlineText;
            this.comment = comment;
            this.lastContent = keyLine;
            this.endLine = keyLine + 1;
        }

        boolean inlineValue() {
            return !inlineText.isEmpty();
        }

        void noteChild(int indentOfChild) {
            if (childIndent < 0) {
                childIndent = indentOfChild;
            }
        }
    }

    final List<String> lines;
    final Map<String, Entry> byKey;
    /** Indentation step used by this file, detected from its nested keys. Default 2. */
    final int unit;

    private YamlLines(List<String> lines, Map<String, Entry> byKey, int unit) {
        this.lines = lines;
        this.byKey = byKey;
        this.unit = unit;
    }

    static YamlLines index(String text) {
        List<String> lines = List.of(text.replace("\r\n", "\n").split("\n", -1));
        Map<String, Entry> byKey = new LinkedHashMap<>();
        List<Entry> all = new ArrayList<>();
        Deque<Entry> open = new ArrayDeque<>();
        int commentStart = -1;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String trimmed = line.strip();
            if (trimmed.isEmpty()) {
                commentStart = -1;
                continue;
            }
            if (trimmed.startsWith("#")) {
                if (commentStart < 0) {
                    commentStart = i;
                }
                continue;
            }

            int indent = indentOf(line, i);
            boolean listItem = trimmed.equals("-") || trimmed.startsWith("- ");

            while (!open.isEmpty()) {
                Entry top = open.peek();
                boolean belongs = indent > top.indent
                        || (listItem && indent == top.indent && !top.inlineValue());
                if (belongs) {
                    break;
                }
                open.pop();
                top.endLine = top.lastContent + 1;
            }

            if (listItem) {
                Entry owner = open.peek();
                if (owner == null || owner.inlineValue()) {
                    throw new Unsupported("list item without an open key at line " + (i + 1));
                }
                owner.hasChildren = true;
                owner.noteChild(indent);
                Split itemSplit = splitComment(trimmed.substring(1));
                owner.itemTexts.add(itemSplit.value());
                owner.itemComments.add(itemSplit.comment());
                touch(open, i);
                commentStart = -1;
                continue;
            }

            Matcher m = KEY.matcher(line);
            if (!m.matches()) {
                throw new Unsupported("unsupported line " + (i + 1) + ": " + trimmed);
            }
            Entry parent = open.peek();
            if (parent == null && indent != 0) {
                throw new Unsupported("indented key without a parent at line " + (i + 1));
            }
            if (parent != null && parent.inlineValue()) {
                throw new Unsupported("key nested under a key with a value at line " + (i + 1));
            }

            String keyRaw = m.group(2);
            List<String> path = new ArrayList<>(parent == null ? List.of() : parent.path);
            path.add(unquote(keyRaw));

            Split split = splitComment(m.group(3));
            checkScalarShape(split.value(), i + 1);

            Entry entry = new Entry(path, i, indent,
                    commentStart >= 0 ? commentStart : i,
                    m.start(3) - 1, keyRaw, split.value(), split.comment());
            String joined = ConfigTree.join(path);
            if (byKey.putIfAbsent(joined, entry) != null) {
                throw new Unsupported("duplicate key " + joined.replace(ConfigTree.SEP, ".")
                        + " at line " + (i + 1));
            }
            if (parent != null) {
                parent.hasChildren = true;
                parent.noteChild(indent);
            }
            open.push(entry);
            all.add(entry);
            touch(open, i);
            commentStart = -1;
        }

        while (!open.isEmpty()) {
            Entry top = open.pop();
            top.endLine = top.lastContent + 1;
        }
        return new YamlLines(lines, byKey, detectUnit(all));
    }

    /** The entry for a dotted path key, or {@link Unsupported} when the file does not contain it. */
    Entry require(String key) {
        Entry entry = byKey.get(key);
        if (entry == null) {
            throw new Unsupported("key not found in file: " + key.replace(ConfigTree.SEP, "."));
        }
        return entry;
    }

    private static void touch(Deque<Entry> open, int line) {
        for (Entry entry : open) {
            entry.lastContent = line;
        }
    }

    private static int indentOf(String line, int index) {
        int spaces = 0;
        while (spaces < line.length() && line.charAt(spaces) == ' ') {
            spaces++;
        }
        if (spaces < line.length() && line.charAt(spaces) == '\t') {
            throw new Unsupported("tab indentation at line " + (index + 1));
        }
        return spaces;
    }

    private static int detectUnit(List<Entry> all) {
        int unit = Integer.MAX_VALUE;
        for (Entry entry : all) {
            if (entry.childIndent > entry.indent) {
                unit = Math.min(unit, entry.childIndent - entry.indent);
            }
        }
        return unit == Integer.MAX_VALUE ? 2 : unit;
    }

    private static void checkScalarShape(String value, int lineNumber) {
        if (value.isEmpty()) {
            return;
        }
        char first = value.charAt(0);
        if (first == '|' || first == '>' || first == '&' || first == '*' || first == '!') {
            throw new Unsupported("block scalars, anchors and tags are not supported (line " + lineNumber + ")");
        }
        if ((first == '"' || first == '\'') && (value.length() < 2 || value.charAt(value.length() - 1) != first)) {
            throw new Unsupported("multi-line quoted string is not supported (line " + lineNumber + ")");
        }
        if ((first == '[' && !value.endsWith("]")) || (first == '{' && !value.endsWith("}"))) {
            throw new Unsupported("multi-line flow collection is not supported (line " + lineNumber + ")");
        }
    }

    static String unquote(String raw) {
        if (raw.length() >= 2) {
            char first = raw.charAt(0);
            if ((first == '"' || first == '\'') && raw.charAt(raw.length() - 1) == first) {
                return raw.substring(1, raw.length() - 1);
            }
        }
        return raw;
    }

    private record Split(String value, String comment) {
    }

    /**
     * Separates the value from a trailing comment. A '#' inside quotes is part of the value.
     * The comment keeps the whitespace in front of it, so it can be put back unchanged.
     */
    static Split splitComment(String rest) {
        char quote = 0;
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (quote != 0) {
                if (quote == '"' && c == '\\') {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }
            } else if (c == '"' || c == '\'') {
                if (rest.substring(0, i).isBlank()) {
                    quote = c;
                }
            } else if (c == '#' && (i == 0 || Character.isWhitespace(rest.charAt(i - 1)))) {
                String head = rest.substring(0, i);
                int valueEnd = head.stripTrailing().length();
                return new Split(head.substring(0, valueEnd).strip(), rest.substring(valueEnd));
            }
        }
        return new Split(rest.strip(), "");
    }
}
