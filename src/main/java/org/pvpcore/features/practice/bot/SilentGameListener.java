package org.pvpcore.features.practice.bot;

/**
 * Packet-listener half of the bot's inert connection pair. It owns a real
 * vanilla {@code ServerGamePacketListenerImpl} built over a
 * {@link SilentConnection}, so the bot player has the connection object
 * vanilla code expects while every outbound packet is dropped by the silent
 * transport and nothing is ever read from a client.
 *
 * <p>The listener's {@code tick()} and {@code resumeFlushing()} are never
 * invoked: the bot is ticked manually through {@code ServerPlayer#doTick} and
 * its connection is not registered with the server network listener. A
 * {@code send} on this listener reaches the silent transport, which settles and
 * releases the packet.</p>
 *
 * <p>No NMS type appears in this class's signatures. Server thread only.</p>
 */
public final class SilentGameListener {

    private final Object handle;

    /** Builds the listener over the silent connection; the cookie comes from the access. */
    public SilentGameListener(ServerPlayerAccess access, Object minecraftServer,
            SilentConnection connection, Object serverPlayer, Object cookie) {
        this.handle = access.newListener(minecraftServer, connection.handle(), serverPlayer, cookie);
    }

    /** The vanilla packet-listener handle owned by this pair. */
    public Object handle() {
        return handle;
    }
}
