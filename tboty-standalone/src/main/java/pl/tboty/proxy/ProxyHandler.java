package pl.tboty.proxy;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.concurrent.ScheduledFuture;
import java.io.EOFException;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Handshake SOCKS5 / SOCKS4 / HTTP CONNECT w Nettym - te same bajty i te same komunikaty błędów
 * co ProxyEntry.open() w modzie. Dopóki proxy nie połączy, kanał "nie jest aktywny" dla Minecrafta.
 */
final class ProxyHandler extends ChannelInboundHandlerAdapter {
    private final ProxyEntry proxy;
    private final InetSocketAddress target;
    private final int timeoutMs;
    private final Consumer<IOException> onFail;
    private ByteBuf buf;
    private int stage;
    private boolean done;
    private ScheduledFuture<?> timeout;

    ProxyHandler(ProxyEntry proxy, InetSocketAddress target, int timeoutMs, Consumer<IOException> onFail) {
        this.proxy = proxy;
        this.target = target;
        this.timeoutMs = timeoutMs;
        this.onFail = onFail;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        this.buf = ctx.alloc().buffer();
        this.timeout = ctx.executor().schedule(() -> this.fail(ctx, new SocketTimeoutException("Read timed out")), this.timeoutMs, TimeUnit.MILLISECONDS);
        try {
            switch (this.proxy.type) {
                case SOCKS5 -> this.write(ctx, this.proxy.user != null ? new byte[]{5, 2, 0, 2} : new byte[]{5, 1, 0});
                case SOCKS4 -> this.socks4Request(ctx);
                case HTTP -> this.httpRequest(ctx);
            }
        } catch (IOException e) {
            this.fail(ctx, e);
        }
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (this.done) {
            ctx.fireChannelRead(msg);
            return;
        }
        ByteBuf in = (ByteBuf) msg;
        try {
            this.buf.writeBytes(in);
        } finally {
            in.release();
        }
        try {
            boolean finished = switch (this.proxy.type) {
                case SOCKS5 -> this.socks5(ctx);
                case SOCKS4 -> this.socks4();
                case HTTP -> this.http();
            };
            if (finished) {
                this.succeed(ctx);
            }
        } catch (IOException e) {
            this.fail(ctx, e);
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        if (!this.done) {
            this.fail(ctx, new EOFException());
            return;
        }
        super.channelInactive(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        if (!this.done) {
            this.fail(ctx, cause instanceof IOException io ? io : new IOException(cause.getMessage(), cause));
            return;
        }
        super.exceptionCaught(ctx, cause);
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        if (this.buf != null && this.buf.refCnt() > 0) {
            this.buf.release();
        }
    }

    private void succeed(ChannelHandlerContext ctx) {
        this.done = true;
        this.timeout.cancel(false);
        ByteBuf rest = this.buf.isReadable() ? this.buf.readRetainedSlice(this.buf.readableBytes()) : null;
        ctx.pipeline().remove(this);
        ctx.fireChannelActive();
        if (rest != null) {
            ctx.fireChannelRead(rest);
        }
    }

    private void fail(ChannelHandlerContext ctx, IOException e) {
        if (this.done) {
            return;
        }
        this.done = true;
        if (this.timeout != null) {
            this.timeout.cancel(false);
        }
        ctx.close();
        this.onFail.accept(e);
    }

    private void write(ChannelHandlerContext ctx, byte[] data) {
        ctx.writeAndFlush(Unpooled.wrappedBuffer(data));
    }

    // ---------------- SOCKS5 ----------------
    // stage 0: wybór metody, 1: odpowiedź na login, 2: odpowiedź CONNECT

    private boolean socks5(ChannelHandlerContext ctx) throws IOException {
        while (true) {
            switch (this.stage) {
                case 0 -> {
                    if (this.buf.readableBytes() < 1) {
                        return false;
                    }
                    if (this.buf.getUnsignedByte(this.buf.readerIndex()) != 5) {
                        throw new IOException("proxy nie jest SOCKS5");
                    }
                    if (this.buf.readableBytes() < 2) {
                        return false;
                    }
                    this.buf.skipBytes(1);
                    int method = this.buf.readUnsignedByte();
                    if (method == 2) {
                        if (this.proxy.user == null) {
                            throw new IOException("proxy wymaga loginu i hasła");
                        }
                        byte[] u = this.proxy.user.getBytes(StandardCharsets.UTF_8);
                        byte[] p = this.proxy.pass.getBytes(StandardCharsets.UTF_8);
                        ByteBuf out = Unpooled.buffer();
                        out.writeByte(1).writeByte(u.length).writeBytes(u).writeByte(p.length).writeBytes(p);
                        ctx.writeAndFlush(out);
                        this.stage = 1;
                    } else if (method != 0) {
                        throw new IOException("proxy nie akceptuje metody logowania (" + method + ")");
                    } else {
                        this.socks5Connect(ctx);
                        this.stage = 2;
                    }
                }
                case 1 -> {
                    if (this.buf.readableBytes() < 2) {
                        return false;
                    }
                    this.buf.skipBytes(1);
                    if (this.buf.readUnsignedByte() != 0) {
                        throw new IOException("proxy odrzuciło login/hasło");
                    }
                    this.socks5Connect(ctx);
                    this.stage = 2;
                }
                default -> {
                    if (this.buf.readableBytes() < 4) {
                        return false;
                    }
                    int i = this.buf.readerIndex();
                    int rep = this.buf.getUnsignedByte(i + 1);
                    int atyp = this.buf.getUnsignedByte(i + 3);
                    int len;
                    switch (atyp) {
                        case 1 -> len = 4;
                        case 3 -> {
                            if (this.buf.readableBytes() < 5) {
                                return false;
                            }
                            len = 1 + this.buf.getUnsignedByte(i + 4);
                        }
                        case 4 -> len = 16;
                        default -> throw new IOException("zła odpowiedź SOCKS5");
                    }
                    if (this.buf.readableBytes() < 4 + len + 2) {
                        return false;
                    }
                    this.buf.skipBytes(4 + len + 2);
                    if (rep != 0) {
                        throw new IOException("proxy nie połączyło z serwerem (SOCKS5 kod " + rep + ")");
                    }
                    return true;
                }
            }
        }
    }

    private void socks5Connect(ChannelHandlerContext ctx) {
        ByteBuf out = Unpooled.buffer();
        out.writeBytes(new byte[]{5, 1, 0});
        InetAddress a = this.target.getAddress();
        if (a instanceof Inet4Address) {
            out.writeByte(1).writeBytes(a.getAddress());
        } else if (a instanceof Inet6Address) {
            out.writeByte(4).writeBytes(a.getAddress());
        } else {
            byte[] h = this.target.getHostString().getBytes(StandardCharsets.US_ASCII);
            out.writeByte(3).writeByte(h.length).writeBytes(h);
        }
        out.writeByte(this.target.getPort() >> 8).writeByte(this.target.getPort() & 0xFF);
        ctx.writeAndFlush(out);
    }

    // ---------------- SOCKS4 ----------------

    private void socks4Request(ChannelHandlerContext ctx) throws IOException {
        InetAddress a = this.target.getAddress();
        if (!(a instanceof Inet4Address)) {
            throw new IOException("SOCKS4 obsługuje tylko IPv4");
        }
        ByteBuf out = Unpooled.buffer();
        out.writeBytes(new byte[]{4, 1, (byte) (this.target.getPort() >> 8), (byte) this.target.getPort()});
        out.writeBytes(a.getAddress());
        if (this.proxy.user != null) {
            out.writeBytes(this.proxy.user.getBytes(StandardCharsets.UTF_8));
        }
        out.writeByte(0);
        ctx.writeAndFlush(out);
    }

    private boolean socks4() throws IOException {
        if (this.buf.readableBytes() < 8) {
            return false;
        }
        byte[] r = new byte[8];
        this.buf.readBytes(r);
        if (r[1] != 90) {
            throw new IOException("proxy nie połączyło z serwerem (SOCKS4 kod " + (r[1] & 0xFF) + ")");
        }
        return true;
    }

    // ---------------- HTTP CONNECT ----------------

    private void httpRequest(ChannelHandlerContext ctx) {
        String hp = this.target.getAddress() != null ? this.target.getAddress().getHostAddress() : this.target.getHostString();
        if (hp.contains(":")) {
            hp = "[" + hp + "]";
        }
        hp = hp + ":" + this.target.getPort();
        StringBuilder sb = new StringBuilder().append("CONNECT ").append(hp).append(" HTTP/1.1\r\n").append("Host: ").append(hp).append("\r\n");
        if (this.proxy.user != null) {
            String auth = Base64.getEncoder().encodeToString((this.proxy.user + ":" + this.proxy.pass).getBytes(StandardCharsets.UTF_8));
            sb.append("Proxy-Authorization: Basic ").append(auth).append("\r\n");
        }
        sb.append("\r\n");
        this.write(ctx, sb.toString().getBytes(StandardCharsets.US_ASCII));
    }

    private boolean http() throws IOException {
        // czyta bajt po bajcie aż do \r\n\r\n - tak jak w modzie (bez zjadania danych po nagłówku)
        StringBuilder sb = new StringBuilder();
        int i = this.buf.readerIndex();
        int end = -1;
        for (int j = i; j < this.buf.writerIndex(); j++) {
            sb.append((char) this.buf.getUnsignedByte(j));
            if (sb.length() > 8192) {
                throw new IOException("za długa odpowiedź proxy HTTP");
            }
            if (sb.length() >= 4 && sb.charAt(sb.length() - 1) == '\n' && sb.toString().endsWith("\r\n\r\n")) {
                end = j + 1;
                break;
            }
        }
        if (end < 0) {
            return false;
        }
        this.buf.readerIndex(end);
        String status = sb.substring(0, sb.indexOf("\r\n"));
        String[] parts = status.split(" ");
        if (parts.length < 2 || !parts[1].equals("200")) {
            throw new IOException("proxy HTTP: " + status);
        }
        return true;
    }
}
