package org.pvpcore.commands.core;

import dev.jorel.commandapi.CommandAPICommand;
import dev.jorel.commandapi.arguments.ArgumentSuggestions;
import dev.jorel.commandapi.arguments.StringArgument;
import dev.jorel.commandapi.executors.CommandArguments;
import dev.jorel.commandapi.executors.CommandExecutor;
import dev.jorel.commandapi.executors.ConsoleCommandExecutor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.pvpcore.PvPCorePlugin;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.pvpcore.config.core.RootConfigCodec;
import org.pvpcore.config.profile.ServerProfile;
import org.pvpcore.config.teleport.TeleportConfigCodec;
import org.pvpcore.features.combat.CombatConfig;
import org.pvpcore.features.combat.CombatConfigCodec;
import org.pvpcore.features.worldgen.WorldGenConfigCodec;
import org.pvpcore.features.teleport.TeleportSettings;
import org.pvpcore.features.teleport.rtp.RtpSettings;
import org.pvpcore.mechanic.Mechanic;

import java.util.Locale;
import java.util.Map;

/**
 * {@code /pvpcore profile <survival|practice|crystal>} applies a server-type
 * preset by writing the existing per-module config values and running the
 * normal reload; {@code /pvpcore features} lists the current toggle state of
 * every module. Profiles never re-apply on their own — admin toggles made
 * afterwards stand until the next explicit apply.
 */
final class ProfileFeatureCommands {

    private ProfileFeatureCommands() {
    }

    static CommandAPICommand profile(PvPCorePlugin plugin) {
        StringArgument name = new StringArgument("profile");
        name.replaceSuggestions(ArgumentSuggestions.strings(info -> new String[]{"survival", "practice", "crystal"}));
        CommandAPICommand command = new CommandAPICommand("profile").withArguments(name);
        command.executes((CommandExecutor) (sender, args) -> handleProfile(plugin, sender, args));
        command.executesConsole((ConsoleCommandExecutor) (sender, args) -> handleProfile(plugin, sender, args));
        return command;
    }

    static CommandAPICommand features(PvPCorePlugin plugin) {
        CommandAPICommand command = new CommandAPICommand("features");
        command.executes((CommandExecutor) (sender, args) -> handleFeatures(plugin, sender));
        command.executesConsole((ConsoleCommandExecutor) (sender, args) -> handleFeatures(plugin, sender));
        return command;
    }

    private static void handleProfile(PvPCorePlugin plugin, CommandSender sender, CommandArguments args) {
        if (!sender.hasPermission("pvpcore.toggle") || !sender.hasPermission("pvpcore.reload")) {
            sender.sendMessage(plugin.messages().get("no-permission"));
            return;
        }
        String raw = (String) args.getOptional("profile").orElse(null);
        var profile = ServerProfile.parse(raw);
        if (profile.isEmpty()) {
            sender.sendMessage(plugin.messages().get("prefix").append(Component.text(
                    "Usage: /pvp-core profile <survival|practice|crystal>", NamedTextColor.RED)));
            return;
        }
        ServerProfile chosen = profile.get();
        java.nio.file.Path root = plugin.getDataFolder().toPath();

        org.pvpcore.config.store.YamlTransaction tx = new org.pvpcore.config.store.YamlTransaction();

        tx.editText(root.resolve(RootConfigCodec.RELATIVE_PATH), current -> RootConfigCodec.MANAGED.patchText(
                current,
                node -> {
                    for (Map.Entry<String, Boolean> entry : chosen.mechanics().entrySet()) {
                        ConfigDocumentIO.put(node, "mechanics." + entry.getKey() + ".enabled", entry.getValue());
                    }
                },
                ConfigDocumentIO.readBundledText(plugin, RootConfigCodec.RELATIVE_PATH)));
        tx.edit(root.resolve("kits/config.yml"), yaml -> {
            yaml.set("enabled", chosen.kitsEnabled());
            yaml.set("kits.load-cooldown-seconds", chosen.kitLoadCooldownSeconds());
            yaml.set("kits.load-overflow", chosen.kitOverflowDrop() ? "drop" : "destroy");
            yaml.set("regear.command-cooldown-seconds", chosen.regearCommandCooldownSeconds());
            yaml.set("regear.damage-cooldown-seconds", chosen.regearDamageCooldownSeconds());
        });
        tx.editText(root.resolve(TeleportConfigCodec.RELATIVE_PATH), current -> TeleportConfigCodec.MANAGED.patchText(
                current,
                node -> {
                    ConfigDocumentIO.put(node, "enabled", chosen.teleportEnabled());
                    ConfigDocumentIO.put(node, "respawn.respect-bed-and-anchor", chosen.respectBedAndAnchor());
                },
                ConfigDocumentIO.readBundledText(plugin, TeleportConfigCodec.RELATIVE_PATH)));
        tx.edit(root.resolve("teleport/rtp.yml"), yaml -> {
            yaml.set("enabled", chosen.rtpEnabled());
            yaml.set("queue.enabled", chosen.rtpqEnabled());
        });
        tx.editText(root.resolve(CombatConfig.RELATIVE_PATH), current -> CombatConfigCodec.MANAGED.patchText(
                current,
                node -> {
                    ConfigDocumentIO.put(node, "enabled", chosen.combatEnabled());
                    ConfigDocumentIO.put(node, "penalty.mode", chosen.penaltyMode());
                    ConfigDocumentIO.put(node, "enforcement.action-bar", chosen.enforcementActionBar());
                    ConfigDocumentIO.put(node, "enforcement.block-teleports", chosen.enforcementBlockTeleports());
                    ConfigDocumentIO.put(node, "enforcement.block-kit-actions", chosen.enforcementBlockKitActions());
                },
                ConfigDocumentIO.readBundledText(plugin, CombatConfig.RELATIVE_PATH)));
        tx.editText(root.resolve(WorldGenConfigCodec.RELATIVE_PATH), current -> WorldGenConfigCodec.MANAGED.patchText(
                current,
                node -> ConfigDocumentIO.put(node, "enabled", chosen.worldgenEnabled()),
                ConfigDocumentIO.readBundledText(plugin, WorldGenConfigCodec.RELATIVE_PATH)));
        tx.edit(root.resolve("practice/config.yml"), yaml -> yaml.set("enabled", chosen.practiceEnabled()));

        try {
            tx.commit();
        } catch (java.io.IOException e) {
            plugin.getLogger().severe("Profile '" + chosen.name() + "' was NOT applied: " + e.getMessage());
            sender.sendMessage(plugin.messages().get("prefix").append(Component.text(
                    "Profile not applied, no files were changed. See console: " + e.getMessage(),
                    NamedTextColor.RED)));
            return;
        }

        CoreCommands.handleReload(plugin, sender);
        sender.sendMessage(plugin.messages().get("prefix").append(Component.text(
                "Profile '" + chosen.name().toLowerCase(Locale.ROOT) + "' applied. "
                        + "Fine-tune with /pvp-core toggle and the module config files.",
                NamedTextColor.GREEN)));
    }

    private static void handleFeatures(PvPCorePlugin plugin, CommandSender sender) {
        if (!sender.hasPermission("pvpcore.use")) {
            sender.sendMessage(plugin.messages().get("no-permission"));
            return;
        }
        sender.sendMessage(Component.text("Feature states:", NamedTextColor.AQUA));

        int total = 0;
        int on = 0;
        if (plugin.mechanics() != null) {
            for (Mechanic mechanic : plugin.mechanics().all()) {
                total++;
                if (mechanic.isEnabled()) on++;
            }
        }
        featureLine(sender, "Mechanics (see /pvpcore list)", on + "/" + total + " on");

        var kitsContext = plugin.kitsContext();
        featureLine(sender, "Kits", kitsContext == null ? "unavailable"
                : kitsContext.isEnabled() ? "enabled" : "disabled in kits/config.yml");

        TeleportSettings teleport = plugin.teleportation() != null ? plugin.teleportation().settings() : null;
        featureLine(sender, "Teleportation", teleport == null ? "unavailable"
                : teleport.enabled() ? "enabled" : "disabled in teleport/config.yml");
        RtpSettings rtp = plugin.teleportation() != null && plugin.teleportation().rtp() != null
                ? plugin.teleportation().rtp().settings() : null;
        featureLine(sender, "Random teleport (/rtp)", rtp == null ? "unavailable"
                : rtp.enabled() ? "enabled" : "disabled in teleport/rtp.yml");
        featureLine(sender, "RTP queue (/rtpq)", rtp == null ? "unavailable"
                : rtp.queueEnabled() ? "enabled" : "disabled (queue.enabled in teleport/rtp.yml)");

        CombatConfig combat = plugin.combat() != null ? plugin.combat().getCombatConfig() : null;
        featureLine(sender, "Combat tag", combat == null ? "unavailable"
                : !combat.enabled() ? "disabled in combat/config.yml"
                : "enabled (penalty=" + combat.penaltyMode().name().toLowerCase(Locale.ROOT)
                        + ", teleports blocked=" + combat.enforcementBlockTeleports()
                        + ", kit actions blocked=" + combat.enforcementBlockKitActions() + ")");

        featureLine(sender, "Practice bot", plugin.practice() == null ? "unavailable"
                : plugin.practice().available() ? "enabled" : "disabled in practice/config.yml");

        featureLine(sender, "World generator", plugin.generation() == null ? "unavailable"
                : plugin.generation().isEnabled() ? "enabled (pvp-core:DESERT, pvp-core:PLAINS)"
                        : "disabled in worldgen/config.yml");
    }

    private static void featureLine(CommandSender sender, String label, String state) {
        sender.sendMessage(Component.text("  " + label + ": ", NamedTextColor.AQUA)
                .append(Component.text(state, NamedTextColor.WHITE)));
    }

}
