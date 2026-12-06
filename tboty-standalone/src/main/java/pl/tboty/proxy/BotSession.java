package pl.tboty.proxy;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelOption;
import io.netty.channel.ConnectTimeoutException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.network.BuiltinFlags;
import org.geysermc.mcprotocollib.network.netty.MinecraftChannelInitializer;
import org.geysermc.mcprotocollib.network.session.ClientNetworkSession;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import pl.tboty.bot.Bot;

/**
 * Sesja MCProtocolLib z własnym proxy (ProxyHandler) - połączenie idzie do proxy, a proxy łączy z serwerem.
 * Błędy połączenia są zamieniane na takie, jakie dawał zwykły Socket w modzie (Proxies je klasyfikuje).
 */
public final class BotSession extends ClientNetworkSession {
    private final InetSocketAddress target;
    private final ProxyEntry entry;
    private final Bot bot;
    private final int timeoutMs;
    private volatile Channel raw;
    private volatile boolean converted;

    public BotSession(InetSocketAddress target, MinecraftProtocol protocol, ProxyEntry entry, Bot bot, int timeoutMs) {
        super(target, protocol, Runnable::run, null, null);
        this.target = target;
        this.entry = entry;
        this.bot = bot;
        this.timeoutMs = timeoutMs;
    }

    public ProxyEntry entry() {
        return this.entry;
    }

    @Override
    public void connect(boolean wait) {
        if (this.disconnected) {
            throw new IllegalStateException("Session has already been disconnected.");
        }
        InetSocketAddress remote = this.entry != null ? new InetSocketAddress(this.entry.host, this.entry.port) : this.target;
        Bootstrap b = new Bootstrap()
                .channelFactory(this.getChannelFactory())
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, this.getFlag(BuiltinFlags.CLIENT_CONNECT_TIMEOUT, 10) * 1000)
                .group(this.getEventLoopGroup())
                .remoteAddress(remote)
                .handler(this.getChannelHandler());
        this.setOptions(b);
        b.connect().addListener(f -> {
            if (!f.isSuccess()) {
                this.disconnect(Component.text("connect failed"), f.cause());
            }
        });
    }

    @Override
    protected ChannelHandler getChannelHandler() {
        return new MinecraftChannelInitializer<ClientNetworkSession>(channel -> {
            this.getPacketProtocol().newClientSession(this);
            return this;
        }, true) {
            @Override
            public void initChannel(Channel channel) throws Exception {
                BotSession.this.raw = channel;
                super.initChannel(channel);
                if (BotSession.this.entry != null) {
                    channel.pipeline().addFirst("tboty-proxy", new ProxyHandler(BotSession.this.entry, BotSession.this.target,
                            BotSession.this.timeoutMs, e -> BotSession.this.disconnect(Component.text("proxy"), e)));
                }
            }
        };
    }

    @Override
    public void disconnect(Component reason, Throwable cause) {
        if (!this.converted && !this.disconnected && this.getChannel() == null) {
            // błąd zanim Minecraft dostał połączenie (łączenie z proxy/serwerem albo handshake proxy)
            this.converted = true;
            if (cause != null) {
                IOException io = socketStyle(cause);
                cause = this.entry != null ? Proxies.failure(this.bot, this.entry, io) : io;
            }
        }
        super.disconnect(reason, cause);
        Channel c = this.raw;
        if (c != null && c.isOpen() && this.getChannel() == null) {
            c.close();
        }
    }

    /** Netty -> komunikaty jak z java.net.Socket. */
    private static IOException socketStyle(Throwable t) {
        if (t instanceof ConnectTimeoutException) {
            return new SocketTimeoutException("Connect timed out");
        }
        if (t instanceof ConnectException ce) {
            String m = ce.getMessage();
            if (m != null && m.contains("Connection refused")) {
                m = "Connection refused";
            } else if (m != null && m.contains("timed out")) {
                return new SocketTimeoutException("Connect timed out");
            }
            return new ConnectException(m);
        }
        if (t instanceof IOException io) {
            return io;
        }
        return new IOException(t.getMessage(), t);
    }
}
