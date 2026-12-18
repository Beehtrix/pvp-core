package org.pvpcore.features.kits;

import com.github.stefvanschie.inventoryframework.pane.StaticPane;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginManagerMock;
import org.pvpcore.PvPCorePlugin;
import org.pvpcore.config.kits.KitsConfigCodec;
import org.pvpcore.gui.base.GuiFrame;
import org.pvpcore.gui.base.GuiScreen;
import org.pvpcore.gui.base.GuiSession;
import org.pvpcore.gui.base.GuiSettingsSchema;
import org.pvpcore.gui.base.GuiSettingsSupport;
import org.pvpcore.gui.kits.GUI;
import org.pvpcore.util.kits.LocationFeature;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every kits write-back goes through a patch method: only the edited key changes, comments
 * stay, a rejected candidate writes nothing, and the live settings are refreshed.
 */
class KitsWriteBackTest {

    private ServerMock server;
    private PvPCorePlugin plugin;
    private KitsContext context;
    private Path file;
    private String template;

    @BeforeEach
    void setUp() throws IOException {
        server = MockBukkit.mock();
        plugin = (PvPCorePlugin) ((PluginManagerMock) server.getPluginManager())
                .loadPlugin(TestPlugin.class);
        GUI.shutdown();
        file = plugin.getDataFolder().toPath().resolve(KitsConfigCodec.RELATIVE_PATH);
        Files.createDirectories(file.getParent());
        template = template();
        Files.writeString(file, template);
        context = new KitsContext(plugin);
        Kits.context = context;
    }

    @AfterEach
    void tearDown() {
        GUI.shutdown();
        Kits.context = null;
        MockBukkit.unmock();
    }

    private static String template() throws IOException {
        try (InputStream in = KitsWriteBackTest.class.getResourceAsStream("/kits/config.yml")) {
            assertNotNull(in, "kits/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    /** Line-by-line diff; asserts the line count did not change. */
    private static List<String> changedLines(String before, String after) {
        List<String> a = List.of(before.split("\n", -1));
        List<String> b = List.of(after.split("\n", -1));
        assertEquals(a.size(), b.size(), "line count changed");
        List<String> changed = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).equals(b.get(i))) {
                changed.add(a.get(i) + " -> " + b.get(i));
            }
        }
        return changed;
    }

    private String read() throws IOException {
        return Files.readString(file);
    }

    @Test
    void publicKitNameChangesExactlyOneLine() throws IOException {
        assertTrue(KitsConfigCodec.setPublicKitName(plugin, "crystal", "Renamed"));

        assertEquals(List.of("    name: Crystal ->     name: Renamed"), changedLines(template, read()));
    }

    @Test
    void publicKitIconChangesExactlyOneLine() throws IOException {
        assertTrue(KitsConfigCodec.setPublicKitIcon(plugin, "crystal", "DIAMOND"));

        assertEquals(List.of("    icon: END_CRYSTAL ->     icon: DIAMOND"), changedLines(template, read()));
    }

    @Test
    void removePublicKitDeletesOnlyThatBlock() throws IOException {
        assertTrue(KitsConfigCodec.removePublicKit(plugin, "crystal"));

        assertEquals(template.replace("  crystal:\n    name: Crystal\n    icon: END_CRYSTAL\n", ""), read());
    }

    @Test
    void settingsPatchChangesExactlyOneLineAndRefreshesTheLiveSet() throws IOException {
        assertTrue(KitsConfigCodec.patchSettings(plugin, Map.of("sounds.enabled", false)));

        assertEquals(List.of("  enabled: true ->   enabled: false"), changedLines(template, read()));
        assertFalse(context.settings().bool("sounds.enabled", true),
                "the typed snapshot must match the file after the write-back");
    }

    @Test
    void rejectedCandidateWritesNothing() throws IOException {
        String before = read();

        assertFalse(KitsConfigCodec.patchSettings(plugin, Map.of("kitroom.pages", 0)));

        assertEquals(before, read());
    }

    @Test
    void guiSettingsSavePatchesOnlyTheStagedKey() throws IOException {
        Player player = server.addPlayer();
        GUI gui = GUI.getOrCreate(plugin, context);
        GuiSettingsSchema.Def def = GuiSettingsSchema.groups().stream()
                .flatMap(group -> group.defs().stream())
                .filter(candidate -> candidate.path().equals("sounds.enabled"))
                .findFirst()
                .orElseThrow();

        GuiSettingsSupport.stage(player, def, false);
        GuiSettingsSupport.save(new ProbeScreen(gui, player), player);

        assertEquals(List.of("  enabled: true ->   enabled: false"), changedLines(template, read()));
        assertFalse(context.settings().bool("sounds.enabled", true));
    }

    private static final class ProbeScreen extends GuiScreen {
        private ProbeScreen(GuiSession session, Player player) {
            super(session, player, 3, GuiFrame.Density.BORDER, "", LocationFeature.GLOBAL);
        }

        @Override
        protected String title() {
            return "probe";
        }

        @Override
        protected void renderContent(StaticPane content) {
        }

        @Override
        protected void renderChrome(StaticPane chrome) {
        }
    }

    /** Loaded by MockBukkit with a real classloader, but skips full startup. */
    public static class TestPlugin extends PvPCorePlugin {
        @Override
        public void onLoad() {
        }

        @Override
        public void onEnable() {
        }

        @Override
        public void onDisable() {
        }
    }
}
