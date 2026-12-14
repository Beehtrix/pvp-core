package org.pvpcore.config.managed;

import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class CommentPreservingWriterTest {

    static String template() throws IOException {
        try (InputStream in = CommentPreservingWriterTest.class.getResourceAsStream("/combat/config.yml")) {
            assertNotNull(in, "combat/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    private static ConfigurationNode parse(String text) throws IOException {
        return ConfigDocumentIO.parseText(text);
    }

    private static ConfigurationNode edited(String text, Consumer<ConfigurationNode> edit) throws IOException {
        ConfigurationNode node = parse(text).copy();
        edit.accept(node);
        return node;
    }

    private static List<String> lines(String text) {
        return List.of(text.split("\n", -1));
    }

    private static String withoutLine(String text, String line) {
        List<String> out = new ArrayList<>(lines(text));
        assertTrue(out.remove(line), "line not in template: " + line);
        return String.join("\n", out);
    }

    // ---- golden tests against the real bundled combat template (Gate C)

    @Test
    void unchangedTreeReturnsTheTextUnchanged() throws IOException {
        String t = template();
        assertEquals(t, CommentPreservingWriter.patch(t, parse(t), parse(t), t));
    }

    @Test
    void changingOneTopLevelValueTouchesExactlyThatLine() throws IOException {
        String t = template();
        String out = CommentPreservingWriter.patch(t, parse(t),
                edited(t, n -> ConfigDocumentIO.put(n, "enabled", true)), t);

        List<String> before = lines(t);
        List<String> after = lines(out);
        assertEquals(before.size(), after.size());
        List<String> changed = new ArrayList<>();
        for (int i = 0; i < before.size(); i++) {
            if (!before.get(i).equals(after.get(i))) {
                changed.add(before.get(i) + " -> " + after.get(i));
            }
        }
        assertEquals(List.of("enabled: false -> enabled: true"), changed);
    }

    @Test
    void changingNestedValueKeepsIndentAndSurroundingComments() throws IOException {
        String t = template();
        String out = CommentPreservingWriter.patch(t, parse(t),
                edited(t, n -> ConfigDocumentIO.put(n, "penalty.mode", "none")), t);

        assertEquals(t.replace("  mode: drop", "  mode: none"), out);
    }

    @Test
    void removingAKeyDeletesOnlyItsLine() throws IOException {
        String t = template();
        String without = withoutLine(t, "  action-bar: true");
        String out = CommentPreservingWriter.patch(t, parse(t), parse(without), t);

        // The comment above the removed key is an orphan and stays. That is a documented limitation.
        assertEquals(without, out);
    }

    @Test
    void addingAKeyInsertsItUnderItsParent() throws IOException {
        String t = template();
        String without = withoutLine(t, "  combat-zone-radius: 10.0");
        String out = CommentPreservingWriter.patch(without, parse(without), parse(t), t);

        assertEquals(lines(t).size(), lines(out).size());
        // Written as 10, not 10.0: numbers are written in canonical form (known limitation).
        assertTrue(out.contains("  combat-zone: false\n  combat-zone-radius: 10\n"), out);
    }

    @Test
    void emptyValuedKeyIsRewrittenNotDuplicated() throws IOException {
        // "enabled:" has a null value, so the tree diff cannot see it; it must still be rewritten
        // in place, not appended a second time (a duplicate key would make the file unmanageable).
        String text = "enabled:\nother: 1\n";
        ConfigurationNode before = parse(text);
        ConfigurationNode after = before.copy();
        ConfigDocumentIO.put(after, "enabled", false);

        assertEquals("enabled: false\nother: 1\n",
                CommentPreservingWriter.patch(text, before, after, text));
    }

    @Test
    void renamingLastChildKeepsTheSectionInPlace() throws IOException {
        String text = "# about parent\nparent:\n  x: 1\n";
        ConfigurationNode after = parse("# about parent\nparent:\n  y: 3\n");

        assertEquals("# about parent\nparent:\n  y: 3\n",
                CommentPreservingWriter.patch(text, parse(text), after, text));
    }

    @Test
    void changedListKeepsTrailingCommentsOnUnchangedItems() throws IOException {
        String text = "whitelist:\n  - APPLE # fruit\n  - STICK # a stick\n";
        ConfigurationNode after = parse("whitelist:\n  - STICK\n  - APPLE\n  - BONE\n");

        // The comment follows its item value when the list is rewritten and reordered.
        assertEquals("whitelist:\n  - STICK # a stick\n  - APPLE # fruit\n  - BONE\n",
                CommentPreservingWriter.patch(text, parse(text), after, text));
    }

    @Test
    void crlfInputIsNormalizedAndPatched() throws IOException {
        String text = "a: 1\r\nb: 2\r\n";
        ConfigurationNode before = parse(text);
        ConfigurationNode after = before.copy();
        ConfigDocumentIO.put(after, "b", 3);

        assertEquals("a: 1\nb: 3\n", CommentPreservingWriter.patch(text, before, after, text));
    }

    // ---- refusals: the writer must throw and never guess

    @Test
    void blockScalarIsRefusedNotGuessed() throws IOException {
        String text = "motd: |\n  line one\n";
        ConfigurationNode before = parse(text);
        ConfigurationNode after = parse("motd: changed\n");
        assertThrows(RuntimeException.class,
                () -> CommentPreservingWriter.patch(text, before, after, text));
    }

    @Test
    void listOfMapsIsRefused() throws IOException {
        ConfigurationNode node = parse("items:\n  - name: a\n");
        assertThrows(RuntimeException.class, () -> ConfigTree.leaves(node));
    }

    @Test
    void quotedHashAndTrailingCommentSurvive() throws IOException {
        String text = "motd: \"a # b\" # note\n";
        ConfigurationNode after = parse("motd: plain\n");
        assertEquals("motd: plain # note\n",
                CommentPreservingWriter.patch(text, parse(text), after, text));
    }
}
