package org.pvpcore.features.practice.bot;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The only reflective surface over the vanilla server classes used by the
 * internal practice bot. Every NMS member is resolved once into a named
 * handle row; a missing required row fails the whole backend closed instead of
 * partly initialising a {@code ServerPlayer}.
 *
 * <p>Resolution metadata is cached in a private holder. No game state is
 * cached: the instance operations always act on the handles passed in by the
 * caller. The handle table is deliberately version-tolerant: members that
 * moved between releases are looked up by a short named fallback chain, and
 * fields are read through declared members with an accessibility override so a
 * public-to-private change (for example {@code Connection.channel}) does not
 * break resolution.</p>
 *
 * <p>Server thread only for every operation that touches a live entity.</p>
 */
public final class ServerPlayerAccess {

    /** Result of resolving the handle table; {@code unavailableDetail} names the first missing handle. */
    public record Availability(boolean handled, String unavailableDetail) {
    }

    private static final String SERVER_PLAYER = "net.minecraft.server.level.ServerPlayer";
    private static final String SERVER_LEVEL = "net.minecraft.server.level.ServerLevel";
    private static final String MINECRAFT_SERVER = "net.minecraft.server.MinecraftServer";
    private static final String GAME_PROFILE = "com.mojang.authlib.GameProfile";
    private static final String CLIENT_INFORMATION = "net.minecraft.server.level.ClientInformation";
    private static final String CONNECTION = "net.minecraft.network.Connection";
    private static final String PACKET_FLOW = "net.minecraft.network.protocol.PacketFlow";
    private static final String PACKET = "net.minecraft.network.protocol.Packet";
    private static final String LISTENER = "net.minecraft.server.network.ServerGamePacketListenerImpl";
    private static final String COMMON_LISTENER_COOKIE = "net.minecraft.server.network.CommonListenerCookie";
    private static final String CHUNK_MAP = "net.minecraft.server.level.ChunkMap";
    private static final String SERVER_CHUNK_CACHE = "net.minecraft.server.level.ServerChunkCache";
    private static final String ENTITY = "net.minecraft.world.entity.Entity";
    private static final String REMOVAL_REASON = "net.minecraft.world.entity.Entity$RemovalReason";
    private static final String LIVING_ENTITY = "net.minecraft.world.entity.LivingEntity";
    private static final String PLAYER = "net.minecraft.world.entity.player.Player";
    private static final String AVATAR = "net.minecraft.world.entity.Avatar";
    private static final String INTERACTION_HAND = "net.minecraft.world.InteractionHand";
    private static final String ITEM_STACK = "net.minecraft.world.item.ItemStack";
    private static final String SYNCED_ENTITY_DATA = "net.minecraft.network.syncher.SynchedEntityData";
    private static final String ENTITY_DATA_ACCESSOR = "net.minecraft.network.syncher.EntityDataAccessor";
    private static final String CRAFT_PLAYER = "org.bukkit.craftbukkit.entity.CraftPlayer";
    private static final String CRAFT_WORLD = "org.bukkit.craftbukkit.CraftWorld";
    private static final String CRAFT_SERVER = "org.bukkit.craftbukkit.CraftServer";
    private static final String PLAYER_LIST = "net.minecraft.server.players.PlayerList";
    private static final String PLAYER_INFO_UPDATE =
            "net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket";
    private static final String PLAYER_INFO_ENTRY = PLAYER_INFO_UPDATE + "$Entry";
    private static final String PLAYER_INFO_REMOVE =
            "net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket";

    private static final List<HandleSpec> HANDLES = List.of(
            // ---- required handles, in the pinned resolution order ----
            new HandleSpec("ServerPlayer#ctor", false, handles -> {
                Class<?> serverPlayer = type(SERVER_PLAYER);
                handles.serverPlayerCtor = constructor(serverPlayer.getConstructor(
                        type(MINECRAFT_SERVER), type(SERVER_LEVEL), type(GAME_PROFILE),
                        type(CLIENT_INFORMATION)));
            }),
            new HandleSpec("GameProfile#ctor", false, handles ->
                    handles.gameProfileCtor = constructor(type(GAME_PROFILE).getConstructor(UUID.class, String.class))),
            new HandleSpec("ClientInformation#factory", false, handles ->
                    handles.clientInformationFactory = method(type(CLIENT_INFORMATION).getMethod("createDefault"))),
            new HandleSpec("Connection#ctor", false, handles ->
                    handles.connectionCtor = constructor(type(CONNECTION).getConstructor(type(PACKET_FLOW)))),
            new HandleSpec("Connection#channelField", false, handles -> {
                Field channel = fieldInHierarchy(type(CONNECTION), "channel");
                handles.channelGetter = getter(channel);
                handles.channelSetter = setter(channel);
                // Channel is an interface from the server's Netty; close() is resolved from the
                // field type so this class needs no compile-time Netty dependency.
                handles.channelClose = method(channel.getType().getMethod("close"));
            }),
            new HandleSpec("Connection#addressField", false, handles ->
                    handles.addressSetter = setter(fieldInHierarchy(type(CONNECTION), "address"))),
            new HandleSpec("ServerGamePacketListenerImpl#ctor", false, handles ->
                    handles.listenerCtor = constructor(type(LISTENER).getConstructor(
                            type(MINECRAFT_SERVER), type(CONNECTION), type(SERVER_PLAYER),
                            type(COMMON_LISTENER_COOKIE)))),
            new HandleSpec("CommonListenerCookie#createInitial", false, handles ->
                    handles.cookieCreateInitial = method(type(COMMON_LISTENER_COOKIE).getMethod(
                            "createInitial", type(GAME_PROFILE), boolean.class))),
            new HandleSpec("markClientLoaded:waitingForRespawn", false, handles ->
                    handles.waitingForRespawnSetter = setter(
                            fieldInHierarchy(type(LISTENER), "waitingForRespawn"))),
            new HandleSpec("markClientLoaded:timeoutTimer", false, handles ->
                    handles.clientLoadedTimeoutSetter = setter(
                            fieldInHierarchy(type(LISTENER), "clientLoadedTimeoutTimer"))),
            new HandleSpec("ServerLevel#addFreshEntity", false, handles ->
                    handles.addFreshEntity = method(type(SERVER_LEVEL).getMethod(
                            "addFreshEntity", type(ENTITY)))),
            new HandleSpec("ChunkMap#serverViewDistanceField", false, handles -> {
                handles.chunkSourceGetter = method(type(SERVER_LEVEL).getMethod("getChunkSource"));
                handles.chunkMapGetter = getter(type(SERVER_CHUNK_CACHE).getField("chunkMap"));
                Field viewDistance = fieldInHierarchy(type(CHUNK_MAP), "serverViewDistance");
                handles.serverViewDistanceGetter = getter(viewDistance);
                handles.serverViewDistanceSetter = setter(viewDistance);
            }),
            new HandleSpec("ServerLevel#playersListGetter", false, handles -> {
                handles.serverLevelGetter = method(type(SERVER_PLAYER).getMethod("level"));
                handles.playersGetter = method(type(SERVER_LEVEL).getMethod("players"));
            }),
            new HandleSpec("ChunkMap#updatePlayerStatus", false, handles ->
                    handles.updatePlayerStatus = method(type(CHUNK_MAP).getDeclaredMethod(
                            "updatePlayerStatus", type(SERVER_PLAYER), boolean.class))),
            new HandleSpec("ServerLevel#removePlayerImmediately", false, handles ->
                    handles.removePlayerImmediately = method(type(SERVER_LEVEL).getMethod(
                            "removePlayerImmediately", type(SERVER_PLAYER), type(REMOVAL_REASON)))),
            new HandleSpec("ServerChunkCache#removeEntity", false, handles ->
                    handles.chunkSourceRemoveEntity = method(type(SERVER_CHUNK_CACHE).getMethod(
                            "removeEntity", type(ENTITY)))),
            new HandleSpec("Entity#moveTo", false, handles -> {
                Class<?> entity = type(ENTITY);
                for (String candidate : List.of("absSnapTo", "snapTo", "moveTo")) {
                    try {
                        handles.moveTo = method(entity.getMethod(candidate,
                                double.class, double.class, double.class, float.class, float.class));
                        handles.moveToMember = candidate;
                        return;
                    } catch (NoSuchMethodException ignored) {
                        // try the next name; the chosen name is recorded for diagnostics
                    }
                }
                throw new NoSuchMethodException("Entity#moveTo (absSnapTo/snapTo/moveTo)");
            }),
            new HandleSpec("ServerPlayer#doTick", false, handles ->
                    handles.doTick = method(type(SERVER_PLAYER).getMethod("doTick"))),
            // Canonical Bukkit wrapper: cached on the handle by Paper; a manually
            // constructed CraftPlayer is a second instance whose health never syncs.
            new HandleSpec("Entity#getBukkitEntity", false, handles ->
                    handles.bukkitEntityGetter = method(type(ENTITY).getMethod("getBukkitEntity"))),
            // Required by controller ruling (2026-12-16), not optional: present on 26.3/26.4, and
            // if a future version drops it, failing the backend closed beats silently losing
            // equipment and shield-active detection. Do not flip this row to optional.
            new HandleSpec("LivingEntity#detectEquipmentUpdates", false, handles -> {
                try {
                    handles.detectEquipmentUpdates = method(
                            type(LIVING_ENTITY).getDeclaredMethod("detectEquipmentUpdates"));
                } catch (NoSuchMethodException moved) {
                    // Paper has exposed it on Player in some builds; the public override is the fallback.
                    handles.detectEquipmentUpdates = method(
                            type(PLAYER).getDeclaredMethod("detectEquipmentUpdates"));
                }
            }),
            new HandleSpec("LivingEntity#updateUsingItem + stopUsingItem", false, handles -> {
                Class<?> living = type(LIVING_ENTITY);
                Class<?> itemStack = type(ITEM_STACK);
                handles.isUsingItem = method(living.getMethod("isUsingItem"));
                handles.getUseItem = method(living.getMethod("getUseItem"));
                handles.getUsedItemHand = method(living.getMethod("getUsedItemHand"));
                handles.getItemInHand = method(living.getMethod("getItemInHand", type(INTERACTION_HAND)));
                handles.isSameItem = method(itemStack.getMethod("isSameItem", itemStack, itemStack));
                handles.updateUsingItem = method(living.getDeclaredMethod("updateUsingItem", itemStack));
                handles.stopUsingItem = method(living.getMethod("stopUsingItem"));
            }),
            new HandleSpec("CraftPlayer#getHandle", false, handles -> {
                Class<?> craftPlayer = type(CRAFT_PLAYER);
                handles.craftPlayerGetHandle = method(craftPlayer.getMethod("getHandle"));
            }),
            // Needed by the bridge: the anchor world's ServerLevel handle.
            new HandleSpec("CraftWorld#handleGetter", false, handles ->
                    handles.craftWorldGetHandle = method(type(CRAFT_WORLD).getMethod("getHandle"))),
            // Needed by the bridge: the MinecraftServer handle behind a ServerLevel.
            new HandleSpec("ServerLevel#serverGetter", false, handles ->
                    handles.serverLevelGetServer = method(type(SERVER_LEVEL).getMethod("getServer"))),
            new HandleSpec("CraftServerHandle#playersField", false, handles -> {
                handles.craftServerGetHandle = method(type(CRAFT_SERVER).getMethod("getHandle"));
                handles.playerListPlayersGetter = getter(
                        fieldInHierarchy(type(PLAYER_LIST), "players"));
            }),
            new HandleSpec("Connection#send", false, handles -> {
                handles.serverPlayerConnectionGetter = getter(
                        fieldInHierarchy(type(SERVER_PLAYER), "connection"));
                handles.listenerSend = method(type(LISTENER).getMethod("send", type(PACKET)));
            }),
            new HandleSpec("RemovalReason#DISCARDED/#KILLED", false, handles -> {
                Class<?> removalReason = type(REMOVAL_REASON);
                handles.discardedReasonGetter = getter(removalReason.getField("DISCARDED"));
                handles.killedReasonGetter = getter(removalReason.getField("KILLED"));
            }),
            // Needed by SilentConnection: vanilla server-side connections are SERVERBOUND
            // (the receiving side); getSending() is the opposite, CLIENTBOUND.
            new HandleSpec("PacketFlow#SERVERBOUND", false, handles ->
                    handles.serverboundFlowGetter = getter(type(PACKET_FLOW).getField("SERVERBOUND"))),

            // ---- optional handles: absence degrades one feature, never the backend ----
            new HandleSpec("ClientboundPlayerInfoUpdatePacket#createPlayerInitializing", true, handles ->
                    handles.createPlayerInitializing = method(type(PLAYER_INFO_UPDATE).getMethod(
                            "createPlayerInitializing", Collection.class))),
            new HandleSpec("ClientboundPlayerInfoUpdatePacket#Entry#ctor", true, handles -> {
                Class<?> entry = type(PLAYER_INFO_ENTRY);
                RecordComponent[] components = entry.getRecordComponents();
                Class<?>[] parameterTypes = new Class<?>[components.length];
                for (int i = 0; i < components.length; i++) {
                    parameterTypes[i] = components[i].getType();
                }
                handles.entryCtor = constructor(entry.getDeclaredConstructor(parameterTypes));
            }),
            new HandleSpec("ClientboundPlayerInfoUpdatePacket#entriesField", true, handles -> {
                Field entries = fieldInHierarchy(type(PLAYER_INFO_UPDATE), "entries");
                handles.entriesGetter = getter(entries);
                handles.entriesSetter = setter(entries);
            }),
            new HandleSpec("ClientboundPlayerInfoRemovePacket#ctor", true, handles ->
                    handles.playerInfoRemoveCtor = constructor(
                            type(PLAYER_INFO_REMOVE).getDeclaredConstructor(List.class))),
            new HandleSpec("Entity#DATA_PLAYER_MODE_CUSTOMISATION", true, handles -> {
                // The accessor moved from Player to its Avatar superclass; the hierarchy walk covers both.
                handles.playerModeCustomisationGetter = getter(
                        fieldInHierarchy(type(PLAYER), "DATA_PLAYER_MODE_CUSTOMISATION"));
                handles.getEntityData = method(type(ENTITY).getMethod("getEntityData"));
                handles.entityDataSetter = method(type(SYNCED_ENTITY_DATA).getMethod(
                        "set", type(ENTITY_DATA_ACCESSOR), Object.class));
            }),
            new HandleSpec("PlayerList#statsField", true, handles ->
                    handles.statsGetter = getter(fieldInHierarchy(type(PLAYER_LIST), "stats"))),
            new HandleSpec("PlayerList#advancementsField", true, handles ->
                    handles.advancementsGetter = getter(fieldInHierarchy(type(PLAYER_LIST), "advancements")))
    );

    private final Handles handles;

    /** Resolves the table (once per JVM) and fails fast when a required handle is missing. */
    public ServerPlayerAccess() {
        Resolution resolution;
        try {
            resolution = Holder.RESOLUTION;
        } catch (Throwable failure) {
            throw new IllegalStateException("ServerPlayerAccess handle resolution failed", failure);
        }
        if (!resolution.availability().handled()) {
            throw new IllegalStateException("ServerPlayerAccess unavailable: "
                    + resolution.availability().unavailableDetail());
        }
        this.handles = resolution.handles();
    }

    /**
     * Resolves the handle table without throwing: a missing class, member or
     * linkage error is reported as {@code handled=false} with the first
     * missing required handle named in the detail.
     */
    public static Availability resolveAvailability() {
        try {
            return Holder.RESOLUTION.availability();
        } catch (Throwable failure) {
            return new Availability(false, "handle resolution failed: " + failure);
        }
    }

    /**
     * Returns the required handle names missing from {@code found}, in table
     * order (first missing first). Pure; null-safe.
     */
    public static List<String> missingHandles(Set<String> found, List<String> required) {
        if (required == null || required.isEmpty()) {
            return List.of();
        }
        List<String> missing = new ArrayList<>();
        for (String name : required) {
            if (found == null || !found.contains(name)) {
                missing.add(name);
            }
        }
        return List.copyOf(missing);
    }

    /** Required handle row names in resolution order (package-private for the table tests). */
    static List<String> requiredHandleNames() {
        List<String> names = new ArrayList<>();
        for (HandleSpec spec : HANDLES) {
            if (!spec.optional()) {
                names.add(spec.name());
            }
        }
        return List.copyOf(names);
    }

    /** Optional handle row names (package-private for the table tests). */
    static List<String> optionalHandleNames() {
        List<String> names = new ArrayList<>();
        for (HandleSpec spec : HANDLES) {
            if (spec.optional()) {
                names.add(spec.name());
            }
        }
        return List.copyOf(names);
    }

    public Object newServerPlayer(Object minecraftServer, Object serverLevel, Object gameProfile,
            Object clientInformation) {
        return invoke("ServerPlayer#ctor", handles.serverPlayerCtor,
                minecraftServer, serverLevel, gameProfile, clientInformation);
    }

    /** Creates a server-side connection handle; it is never registered with the network listener. */
    public Object newConnection() {
        Object flow = invoke("PacketFlow#SERVERBOUND", handles.serverboundFlowGetter);
        return invoke("Connection#ctor", handles.connectionCtor, flow);
    }

    /** Attaches the inert channel and placeholder remote address to a connection handle. */
    public void attachConnectionTransport(Object connection, Object channel, Object address) {
        invoke("Connection#channelField", handles.channelSetter, connection, channel);
        invoke("Connection#addressField", handles.addressSetter, connection, address);
    }

    /** Creates the packet listener over an already-transported connection. */
    public Object newListener(Object minecraftServer, Object connection, Object serverPlayer, Object cookie) {
        return invoke("ServerGamePacketListenerImpl#ctor", handles.listenerCtor,
                minecraftServer, connection, serverPlayer, cookie);
    }

    /** Builds the initial listener cookie for a bot profile. */
    public Object createInitialCookie(Object gameProfile) {
        return invoke("CommonListenerCookie#createInitial", handles.cookieCreateInitial, gameProfile, false);
    }

    public Object newGameProfile(UUID uuid, String name) {
        return invoke("GameProfile#ctor", handles.gameProfileCtor, uuid, name);
    }

    public Object defaultClientInformation() {
        return invoke("ClientInformation#factory", handles.clientInformationFactory);
    }

    /** Optional-handle op: callers must check {@link #hasPlayerInfoHandles()} first. */
    public Object newPlayerInfoAddPacket(Object serverPlayer) {
        requirePlayerInfoHandles("newPlayerInfoAddPacket");
        Object packet = invoke("ClientboundPlayerInfoUpdatePacket#createPlayerInitializing",
                handles.createPlayerInitializing, List.of(serverPlayer));
        List<?> entries = (List<?>) invoke("ClientboundPlayerInfoUpdatePacket#entriesField",
                handles.entriesGetter, packet);
        List<Object> unlisted = new ArrayList<>(entries.size());
        for (Object entry : entries) {
            unlisted.add(withListedFalse(entry));
        }
        invoke("ClientboundPlayerInfoUpdatePacket#entriesField", handles.entriesSetter,
                packet, List.copyOf(unlisted));
        return packet;
    }

    /** Optional-handle op: callers must check {@link #hasPlayerInfoHandles()} first. */
    public Object newPlayerInfoRemovePacket(UUID uuid) {
        requirePlayerInfoHandles("newPlayerInfoRemovePacket");
        return invoke("ClientboundPlayerInfoRemovePacket#ctor", handles.playerInfoRemoveCtor, List.of(uuid));
    }

    public void sendToPlayer(Object craftPlayerHandle, Object packet) {
        Object serverPlayer = serverPlayerHandle(craftPlayerHandle);
        Object listener = invoke("Connection#send", handles.serverPlayerConnectionGetter, serverPlayer);
        invoke("Connection#send", handles.listenerSend, listener, packet);
    }

    /** The canonical Bukkit wrapper for a ServerPlayer (Paper caches it on the handle). */
    public Object bukkitEntity(Object serverPlayer) {
        return invoke("Entity#getBukkitEntity", handles.bukkitEntityGetter, serverPlayer);
    }

    /** The vanilla player handle behind a CraftPlayer. */
    public Object serverPlayerHandle(Object craftPlayer) {
        return invoke("CraftPlayer#getHandle", handles.craftPlayerGetHandle, craftPlayer);
    }

    /** The ServerLevel handle behind a Bukkit world. */
    public Object serverLevelHandle(Object world) {
        return invoke("CraftWorld#handleGetter", handles.craftWorldGetHandle, world);
    }

    /** The MinecraftServer handle behind a ServerLevel. */
    public Object minecraftServerHandle(Object serverLevel) {
        return invoke("ServerLevel#serverGetter", handles.serverLevelGetServer, serverLevel);
    }

    /** Read-only view of the NMS player list; used for the "bot was never listed" assert. */
    public List<?> serverPlayerList(Object craftServer) {
        Object playerList = invoke("CraftServerHandle#playersField",
                handles.craftServerGetHandle, craftServer);
        return (List<?>) invoke("CraftServerHandle#playersField",
                handles.playerListPlayersGetter, playerList);
    }

    /** The vanilla removal reason for a despawn that is not a death. */
    public Object discardedRemovalReason() {
        return invoke("RemovalReason#DISCARDED/#KILLED", handles.discardedReasonGetter);
    }

    /** The vanilla removal reason for a killed entity (the corpse path). */
    public Object killedRemovalReason() {
        return invoke("RemovalReason#DISCARDED/#KILLED", handles.killedReasonGetter);
    }

    public void markClientLoaded(Object listener) {
        invoke("markClientLoaded:waitingForRespawn", handles.waitingForRespawnSetter, listener, false);
        invoke("markClientLoaded:timeoutTimer", handles.clientLoadedTimeoutSetter, listener, 0);
    }

    public void addFreshEntityGuarded(Object serverLevel, Object serverPlayer) {
        Object chunkMap = chunkMap(serverLevel);
        int previousViewDistance = (int) invoke("ChunkMap#serverViewDistanceField",
                handles.serverViewDistanceGetter, chunkMap);
        try {
            invoke("ChunkMap#serverViewDistanceField", handles.serverViewDistanceSetter, chunkMap, -1);
            Object added = invoke("ServerLevel#addFreshEntity", handles.addFreshEntity,
                    serverLevel, serverPlayer);
            if (!Boolean.TRUE.equals(added)) {
                throw new IllegalStateException("ServerLevel#addFreshEntity returned false");
            }
        } finally {
            invoke("ChunkMap#serverViewDistanceField", handles.serverViewDistanceSetter,
                    chunkMap, previousViewDistance);
        }
    }

    public void removeFromLevelPlayerLists(Object serverPlayer) {
        Object serverLevel = invoke("ServerLevel#playersListGetter",
                handles.serverLevelGetter, serverPlayer);
        List<?> players = (List<?>) invoke("ServerLevel#playersListGetter",
                handles.playersGetter, serverLevel);
        if (!players.remove(serverPlayer)) {
            return;
        }
        Object chunkMap = chunkMap(serverLevel);
        invoke("ChunkMap#updatePlayerStatus", handles.updatePlayerStatus,
                chunkMap, serverPlayer, false);
    }

    public void removePlayerImmediately(Object serverLevel, Object serverPlayer, Object removalReason) {
        invoke("ServerLevel#removePlayerImmediately", handles.removePlayerImmediately,
                serverLevel, serverPlayer, removalReason);
    }

    public void removeEntityFromChunkSource(Object serverLevel, Object serverPlayer) {
        Object chunkSource = invoke("ChunkMap#serverViewDistanceField",
                handles.chunkSourceGetter, serverLevel);
        invoke("ServerChunkCache#removeEntity", handles.chunkSourceRemoveEntity,
                chunkSource, serverPlayer);
    }

    public void setPosition(Object serverPlayer, double x, double y, double z, float yaw, float pitch) {
        invoke("Entity#moveTo (" + handles.moveToMember + ")", handles.moveTo,
                serverPlayer, x, y, z, yaw, pitch);
    }

    public void doTick(Object serverPlayer) {
        invoke("ServerPlayer#doTick", handles.doTick, serverPlayer);
    }

    /**
     * Runs Paper's equipment-change detection and keeps a raised shield's
     * remaining time and blocking progress advancing. Equipment detection is
     * a required handle (controller ruling): the backend fails closed when it
     * cannot be resolved rather than degrading silently.
     */
    public void refreshEquipmentAndActiveItem(Object serverPlayer) {
        invoke("LivingEntity#detectEquipmentUpdates", handles.detectEquipmentUpdates, serverPlayer);
        if ((boolean) invoke("LivingEntity#updateUsingItem + stopUsingItem",
                handles.isUsingItem, serverPlayer)) {
            Object hand = invoke("LivingEntity#updateUsingItem + stopUsingItem",
                    handles.getUsedItemHand, serverPlayer);
            Object held = invoke("LivingEntity#updateUsingItem + stopUsingItem",
                    handles.getItemInHand, serverPlayer, hand);
            Object useItem = invoke("LivingEntity#updateUsingItem + stopUsingItem",
                    handles.getUseItem, serverPlayer);
            if ((boolean) invoke("LivingEntity#updateUsingItem + stopUsingItem",
                    handles.isSameItem, held, useItem)) {
                invoke("LivingEntity#updateUsingItem + stopUsingItem",
                        handles.updateUsingItem, serverPlayer, held);
            } else {
                invoke("LivingEntity#updateUsingItem + stopUsingItem",
                        handles.stopUsingItem, serverPlayer);
            }
        }
    }

    /** Optional-handle op: no-op when the skin-flags accessor is absent on this version. */
    public void applySkinFlags(Object serverPlayer) {
        if (handles.playerModeCustomisationGetter == null) {
            return;
        }
        Object accessor = invoke("Entity#DATA_PLAYER_MODE_CUSTOMISATION",
                handles.playerModeCustomisationGetter);
        Object entityData = invoke("Entity#DATA_PLAYER_MODE_CUSTOMISATION",
                handles.getEntityData, serverPlayer);
        invoke("Entity#DATA_PLAYER_MODE_CUSTOMISATION",
                handles.entityDataSetter, entityData, accessor, (byte) 0xFF);
    }

    public void closeConnection(Object connection) {
        Object channel = invoke("Connection#channelField", handles.channelGetter, connection);
        if (channel != null) {
            invoke("Connection#channelField", handles.channelClose, channel);
        }
    }

    public boolean hasPlayerInfoHandles() {
        return handles.createPlayerInitializing != null
                && handles.entryCtor != null
                && handles.entriesGetter != null
                && handles.entriesSetter != null
                && handles.playerInfoRemoveCtor != null;
    }

    private Object chunkMap(Object serverLevel) {
        Object chunkSource = invoke("ChunkMap#serverViewDistanceField",
                handles.chunkSourceGetter, serverLevel);
        return invoke("ChunkMap#serverViewDistanceField", handles.chunkMapGetter, chunkSource);
    }

    private Object withListedFalse(Object entry) {
        RecordComponent[] components = entry.getClass().getRecordComponents();
        Object[] values = new Object[components.length];
        for (int i = 0; i < components.length; i++) {
            try {
                values[i] = components[i].getAccessor().invoke(entry);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("ServerPlayerAccess handle "
                        + "'ClientboundPlayerInfoUpdatePacket#Entry#ctor' failed: " + failure, failure);
            }
            if ("listed".equals(components[i].getName())) {
                values[i] = Boolean.FALSE;
            }
        }
        return invoke("ClientboundPlayerInfoUpdatePacket#Entry#ctor", handles.entryCtor, values);
    }

    private void requirePlayerInfoHandles(String operation) {
        if (!hasPlayerInfoHandles()) {
            throw new IllegalStateException("ServerPlayerAccess " + operation
                    + " needs the optional player-info handles, which are unavailable on this server");
        }
    }

    private Object invoke(String member, MethodHandle handle, Object... arguments) {
        if (handle == null) {
            throw new IllegalStateException("ServerPlayerAccess handle '" + member + "' is unavailable");
        }
        try {
            return handle.invokeWithArguments(arguments);
        } catch (Throwable failure) {
            Throwable cause = failure;
            while (cause instanceof InvocationTargetException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            throw new IllegalStateException(
                    "ServerPlayerAccess handle '" + member + "' failed: " + cause, cause);
        }
    }

    private static Class<?> type(String binaryName) throws ClassNotFoundException {
        // initialize=false: resolving the table must not run Minecraft static initialisers
        // (registries are only bootstrapped later in server startup).
        return Class.forName(binaryName, false, ServerPlayerAccess.class.getClassLoader());
    }

    private static MethodHandle constructor(java.lang.reflect.Constructor<?> constructor)
            throws IllegalAccessException {
        constructor.setAccessible(true);
        return MethodHandles.lookup().unreflectConstructor(constructor);
    }

    private static MethodHandle method(Method method) throws IllegalAccessException {
        method.setAccessible(true);
        return MethodHandles.lookup().unreflect(method);
    }

    private static MethodHandle getter(Field field) throws IllegalAccessException {
        field.setAccessible(true);
        return MethodHandles.lookup().unreflectGetter(field);
    }

    private static MethodHandle setter(Field field) throws IllegalAccessException {
        field.setAccessible(true);
        return MethodHandles.lookup().unreflectSetter(field);
    }

    private static Field fieldInHierarchy(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // keep walking up; Paper moves members between superclasses across versions
            }
        }
        throw new NoSuchFieldException(name + " in " + type.getName());
    }

    private static Resolution resolve() {
        Handles handles = new Handles();
        Set<String> found = new LinkedHashSet<>();
        List<String> required = new ArrayList<>();
        for (HandleSpec spec : HANDLES) {
            if (!spec.optional()) {
                required.add(spec.name());
            }
            try {
                spec.lookup().resolve(handles);
                found.add(spec.name());
            } catch (Throwable ignored) {
                // Reported by name through missingHandles; never partial-init from here.
            }
        }
        List<String> missing = missingHandles(found, required);
        Availability availability = missing.isEmpty()
                ? new Availability(true, "")
                : new Availability(false, "missing handle '" + missing.get(0) + "'");
        return new Resolution(handles, availability);
    }

    private record HandleSpec(String name, boolean optional, Lookup lookup) {
    }

    @FunctionalInterface
    private interface Lookup {
        void resolve(Handles handles) throws Throwable;
    }

    private record Resolution(Handles handles, Availability availability) {
    }

    private static final class Holder {
        private static final Resolution RESOLUTION = resolve();
    }

    /**
     * Resolved members grouped by handle row. Fields of one row are all-or-
     * nothing at the row level: a row only counts as found when its lambda
     * completed, so a half-resolved group is never treated as available.
     */
    private static final class Handles {
        // ServerPlayer#ctor
        MethodHandle serverPlayerCtor;

        // GameProfile#ctor
        MethodHandle gameProfileCtor;

        // ClientInformation#factory
        MethodHandle clientInformationFactory;

        // Connection#ctor
        MethodHandle connectionCtor;

        // Connection#channelField
        MethodHandle channelGetter;
        MethodHandle channelSetter;
        MethodHandle channelClose;

        // Connection#addressField
        MethodHandle addressSetter;

        // ServerGamePacketListenerImpl#ctor
        MethodHandle listenerCtor;

        // CommonListenerCookie#createInitial
        MethodHandle cookieCreateInitial;

        // markClientLoaded:waitingForRespawn
        MethodHandle waitingForRespawnSetter;

        // markClientLoaded:timeoutTimer
        MethodHandle clientLoadedTimeoutSetter;

        // ServerLevel#addFreshEntity
        MethodHandle addFreshEntity;

        // ChunkMap#serverViewDistanceField
        MethodHandle chunkSourceGetter;
        MethodHandle chunkMapGetter;
        MethodHandle serverViewDistanceGetter;
        MethodHandle serverViewDistanceSetter;

        // ServerLevel#playersListGetter
        MethodHandle serverLevelGetter;
        MethodHandle playersGetter;

        // ChunkMap#updatePlayerStatus
        MethodHandle updatePlayerStatus;

        // ServerLevel#removePlayerImmediately
        MethodHandle removePlayerImmediately;

        // ServerChunkCache#removeEntity
        MethodHandle chunkSourceRemoveEntity;

        // Entity#moveTo
        MethodHandle moveTo;
        String moveToMember;

        // ServerPlayer#doTick
        MethodHandle doTick;

        // Entity#getBukkitEntity
        MethodHandle bukkitEntityGetter;

        // LivingEntity#detectEquipmentUpdates
        MethodHandle detectEquipmentUpdates;

        // LivingEntity#updateUsingItem + stopUsingItem
        MethodHandle isUsingItem;
        MethodHandle getUseItem;
        MethodHandle getUsedItemHand;
        MethodHandle getItemInHand;
        MethodHandle isSameItem;
        MethodHandle updateUsingItem;
        MethodHandle stopUsingItem;

        // CraftPlayer#getHandle
        MethodHandle craftPlayerGetHandle;

        // CraftWorld#handleGetter
        MethodHandle craftWorldGetHandle;

        // ServerLevel#serverGetter
        MethodHandle serverLevelGetServer;

        // CraftServerHandle#playersField
        MethodHandle craftServerGetHandle;
        MethodHandle playerListPlayersGetter;

        // Connection#send
        MethodHandle serverPlayerConnectionGetter;
        MethodHandle listenerSend;

        // RemovalReason#DISCARDED/#KILLED
        MethodHandle discardedReasonGetter;
        MethodHandle killedReasonGetter;

        // PacketFlow#SERVERBOUND
        MethodHandle serverboundFlowGetter;

        // ClientboundPlayerInfoUpdatePacket#createPlayerInitializing (optional)
        MethodHandle createPlayerInitializing;

        // ClientboundPlayerInfoUpdatePacket#Entry#ctor (optional)
        MethodHandle entryCtor;

        // ClientboundPlayerInfoUpdatePacket#entriesField (optional)
        MethodHandle entriesGetter;
        MethodHandle entriesSetter;

        // ClientboundPlayerInfoRemovePacket#ctor (optional)
        MethodHandle playerInfoRemoveCtor;

        // Entity#DATA_PLAYER_MODE_CUSTOMISATION (optional)
        MethodHandle playerModeCustomisationGetter;
        MethodHandle getEntityData;
        MethodHandle entityDataSetter;

        // PlayerList#statsField / #advancementsField (optional, cleanup maps)
        MethodHandle statsGetter;
        MethodHandle advancementsGetter;
    }
}
