package org.pvpcore.features.practice.bot;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

import java.io.IOException;
import java.net.SocketAddress;

/**
 * Inert network transport for the internal bot: it owns a real vanilla
 * connection handle whose channel is an in-memory {@link EmbeddedChannel} and
 * whose remote address is a placeholder. Every outbound packet is released and
 * its promise completed, so vanilla send paths observe a successful write
 * without a client on the other end, and no socket is ever opened or ticked.
 *
 * <p>The connection is never registered with the server network listener, so
 * its tick and flush paths never run. Inbound data is never delivered, hence no
 * packet listener is installed (a play listener would also be rejected by
 * {@code Connection#setListenerForServerboundHandshake}, which requires the
 * serverbound handshake protocol).</p>
 *
 * <p>No NMS type appears in this class's signatures; the connection handle is
 * owned by {@link ServerPlayerAccess}. Server thread only.</p>
 */
public final class SilentConnection {

    private final Object handle;
    private final Channel channel;
    private boolean closed;

    /**
     * Creates the connection handle and attaches the inert transport.
     *
     * @throws IOException when the access is missing
     * @throws IllegalStateException when a required NMS handle cannot be resolved or invoked
     */
    public SilentConnection(ServerPlayerAccess access) throws IOException {
        if (access == null) {
            throw new IOException("ServerPlayerAccess is required for the silent connection");
        }
        this.handle = access.newConnection();
        this.channel = new EmbeddedChannel(new OutboundDropper());
        access.attachConnectionTransport(handle, channel, new InertSocketAddress());
    }

    /** The vanilla connection handle owned by this transport. */
    public Object handle() {
        return handle;
    }

    /** True until this transport is closed. */
    public boolean isConnected() {
        return !closed && channel.isActive();
    }

    /** Closes the in-memory channel; idempotent and never throws. */
    public void closeSilently() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            channel.close();
        } catch (RuntimeException ignored) {
            // best-effort close; the transport is inert either way
        }
    }

    /** Releases every outbound message and completes its promise as a successful write. */
    private static final class OutboundDropper extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
            ReferenceCountUtil.release(message);
            promise.trySuccess();
        }
    }

    /** Placeholder address: the bot has no socket. */
    private static final class InertSocketAddress extends SocketAddress {
    }
}
