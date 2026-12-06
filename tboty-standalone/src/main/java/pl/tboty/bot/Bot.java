package pl.tboty.bot;

import io.netty.handler.timeout.ReadTimeoutException;
import io.netty.handler.timeout.WriteTimeoutException;
import java.io.BufferedWriter;
import java.io.EOFException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.naming.directory.Attribute;
import javax.naming.directory.InitialDirContext;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.cloudburstmc.math.vector.Vector3d;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.network.BuiltinFlags;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.compression.CompressionConfig;
import org.geysermc.mcprotocollib.network.compression.ZlibCompression;
import org.geysermc.mcprotocollib.network.event.session.ConnectedEvent;
import org.geysermc.mcprotocollib.network.event.session.DisconnectedEvent;
import org.geysermc.mcprotocollib.network.event.session.PacketErrorEvent;
import org.geysermc.mcprotocollib.network.event.session.SessionAdapter;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.geysermc.mcprotocollib.protocol.data.game.KnownPack;
import org.geysermc.mcprotocollib.protocol.data.game.PlayerListEntry;
import org.geysermc.mcprotocollib.protocol.data.game.PlayerListEntryAction;
import org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry;
import org.geysermc.mcprotocollib.protocol.data.game.ResourcePackStatus;
import org.geysermc.mcprotocollib.protocol.data.game.chat.ChatType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeModifier;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.ModifierOperation;
import org.geysermc.mcprotocollib.protocol.data.game.entity.object.Direction;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.HandPreference;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerAction;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerSpawnInfo;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerState;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PositionElement;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ClickItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerActionType;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.DropItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.CreativeGrabAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.FillStackAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.MoveToHotbarAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ShiftClickItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockChangeEntry;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityInfo;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityType;
import org.geysermc.mcprotocollib.protocol.data.game.level.notify.GameEvent;
import org.geysermc.mcprotocollib.protocol.data.game.scoreboard.CollisionRule;
import org.geysermc.mcprotocollib.protocol.data.game.scoreboard.TeamAction;
import org.geysermc.mcprotocollib.protocol.data.game.setting.ChatVisibility;
import org.geysermc.mcprotocollib.protocol.data.game.setting.ParticleStatus;
import org.geysermc.mcprotocollib.protocol.data.game.setting.SkinPart;
import org.geysermc.mcprotocollib.protocol.data.handshake.HandshakeIntent;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundDisconnectPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundPingPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundResourcePackPopPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundResourcePackPushPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundStoreCookiePacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundTransferPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundClientInformationPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundCustomPayloadPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundPongPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundResourcePackPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundFinishConfigurationPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundSelectKnownPacks;
import org.geysermc.mcprotocollib.protocol.packet.configuration.serverbound.ServerboundFinishConfigurationPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.serverbound.ServerboundSelectKnownPacks;
import org.geysermc.mcprotocollib.protocol.packet.cookie.clientbound.ClientboundCookieRequestPacket;
import org.geysermc.mcprotocollib.protocol.packet.cookie.serverbound.ServerboundCookieResponsePacket;
import org.geysermc.mcprotocollib.protocol.packet.handshake.serverbound.ClientIntentionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundBundlePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundDisguisedChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerInfoRemovePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerInfoUpdatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRespawnPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundStartConfigurationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundSystemChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundEntityPositionSyncPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveEntitiesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityMotionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundTeleportEntityPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundUpdateAttributesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerAbilitiesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerRotationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetHealthPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetHeldSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddEntityPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetCursorItemPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetPlayerInventoryPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockEntityDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockUpdatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundChunkBatchFinishedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundChunkBatchStartPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundExplodePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundForgetLevelChunkPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundGameEventPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundOpenSignEditorPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundSectionBlocksUpdatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.scoreboard.ClientboundSetPlayerTeamPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.title.ClientboundSetActionBarTextPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.title.ClientboundSetSubtitleTextPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.title.ClientboundSetTitleTextPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundChatCommandPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundClientCommandPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundClientTickEndPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundConfigurationAcknowledgedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundPlayerLoadedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClosePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundRenameItemPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundChunkBatchReceivedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundPlayerInputPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundSignUpdatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundMovePlayerPosPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundMovePlayerPosRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundMovePlayerRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundMovePlayerStatusOnlyPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerActionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerCommandPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSetCarriedItemPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSwingPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundCustomQueryPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundHelloPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundLoginCompressionPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundLoginDisconnectPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundLoginFinishedPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.serverbound.ServerboundCustomQueryAnswerPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.serverbound.ServerboundHelloPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.serverbound.ServerboundLoginAcknowledgedPacket;
import pl.tboty.Bots;
import pl.tboty.Paths;
import pl.tboty.proxy.BotSession;
import pl.tboty.proxy.Proxies;
import pl.tboty.proxy.ProxyEntry;

/**
 * Bot - port pl.easybot.bot.Bot na MCProtocolLib (bez Minecrafta).
 * Cała logika bota (pakiety, tick, akcje) wykonuje się po kolei na jego {@link Worker}.
 */
public final class Bot {
    public static final String DEFAULT_SERVER = "localhost";
    private static final int MAX_LINES = 1000;
    private static final Pattern CODE = Pattern.compile("\\d{3,}");
    private static final int PROTOCOL = 769;
    public final String name;
    public final String server;
    public final int slot;
    private final UUID uuid;
    private final List<Line> lines = new ArrayList<>();
    private final Worker worker = new Worker();
    private final List<String> chatTypes = new ArrayList<>();
    private final Map<String, NbtMap> dimensionTypes = new HashMap<>();
    private final List<String> dimensionTypeIds = new ArrayList<>();
    private final Map<Key, byte[]> cookies = new HashMap<>();
    private final Set<String> brokenPackets = new HashSet<>();
    private final Packs packs;
    private volatile State state = State.CONNECTING;
    private volatile boolean stopping;
    private volatile int version;
    private volatile int gen;
    private volatile String[] transfer;
    private volatile BotSession session;
    private volatile boolean finished;
    private volatile boolean tickQueued;
    private boolean joined;
    private boolean inWorld;
    private volatile boolean positioned;
    private final Body body = new Body();
    private World world;
    private String dimension;
    private int entityId;
    private int loadStep;
    private boolean loaded;
    private int loadTicks;
    private long tickCount;
    private double lastX;
    private double lastY;
    private double lastZ;
    private float lastYaw;
    private float lastPitch;
    private boolean lastOnGround;
    private boolean lastHorizontal;
    private int sincePosition;
    private BatchSize batch = new BatchSize();
    private volatile boolean dead;
    private String actionBar = "";
    private volatile long connectedAt;
    private volatile boolean registries;
    private final Object invLock = new Object();
    private ItemStack[] player = new ItemStack[46];
    private Window window;
    private ItemStack cursor;
    private int selected;
    private int revision;
    private int sequence;
    private boolean using;
    private ItemStack anvilTracked;
    private String anvilName;
    private SignEdit signEdit;
    private ScheduledFuture<?> signTimeout;
    private long lastAuth;
    private int authTries;
    private boolean rulesSeen;
    private boolean rulesClicked;
    private boolean frozen;
    private int rulesTries;
    private final Entities entities = new Entities();
    private final Wander wander = new Wander();
    private boolean[] lastInput = new boolean[7];
    private boolean spectator;
    private long calmUntil;
    private long authHold;
    private boolean rulesDone;
    private boolean trust;
    private int trustClicks;
    private int trustWindow = -1;
    private int trustWait;
    private boolean trustListed;
    private boolean lastSprint;
    private final ArrayDeque<Long> setbacks = new ArrayDeque<>();
    private long walkBanUntil;
    private static BufferedWriter file;

    public Bot(String name, String server, int slot) {
        McData.load();
        this.name = name;
        this.server = server;
        this.slot = slot;
        this.uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        this.packs = new Packs(name, this.uuid, this::packStatus);
        this.worker.execute(this::connect);
    }

    public State state() {
        return this.state;
    }

    public boolean active() {
        return this.state != State.OFFLINE;
    }

    public int version() {
        return this.version;
    }

    public UUID uuid() {
        return this.uuid;
    }

    public List<Line> lines() {
        synchronized (this.lines) {
            return new ArrayList<>(this.lines);
        }
    }

    public void clear() {
        synchronized (this.lines) {
            this.lines.clear();
        }
        this.version++;
    }

    public long onlineMillis() {
        return this.state == State.PLAY && this.connectedAt > 0L ? System.currentTimeMillis() - this.connectedAt : 0L;
    }

    public String position() {
        return this.positioned ? String.format(Locale.ROOT, "%.0f %.0f %.0f", this.body.x, this.body.y, this.body.z) : null;
    }

    // =====================================================================
    // połączenie
    // =====================================================================

    private void connect() {
        if (this.stopping) {
            this.finish();
            return;
        }
        String[] t = this.transfer;
        String host;
        int port;
        if (t != null) {
            host = t[0];
            port = Integer.parseInt(t[1]);
        } else {
            String[] hp = parseAddress(this.server);
            host = hp[0];
            port = Integer.parseInt(hp[1]);
        }
        boolean isTransfer = t != null;
        this.transfer = null;
        int g = ++this.gen;
        this.closeSession();
        this.state = State.CONNECTING;
        this.inWorld = false;
        this.world = null;
        this.positioned = false;
        this.registries = false;
        this.resetInventory();
        this.version++;
        this.log((isTransfer ? "Serwer przenosi bota na " : "Szukam adresu ") + host + (port != 25565 ? ":" + port : "") + "...");
        Worker.IO.execute(() -> {
            InetSocketAddress target;
            try {
                target = resolve(host, port);
            } catch (Exception e) {
                this.worker.execute(() -> {
                    if (g == this.gen) {
                        this.failed(new UnknownHostException("nie znaleziono serwera " + host));
                    }
                });
                return;
            }
            this.worker.execute(() -> {
                if (g == this.gen) {
                    this.open(g, target, isTransfer);
                }
            });
        });
    }

    private void open(int g, InetSocketAddress target, boolean isTransfer) {
        if (this.stopping) {
            this.finish();
            return;
        }
        this.log("Łączę z " + target.getHostString() + ":" + target.getPort() + " (" + target.getAddress().getHostAddress() + ")");
        ProxyEntry proxy;
        try {
            proxy = Proxies.prepare(this);
        } catch (IOException e) {
            this.failed(e);
            return;
        }
        MinecraftProtocol protocol = new MinecraftProtocol(new GameProfile(this.uuid, this.name), null);
        protocol.setUseDefaultListeners(false);
        BotSession s = new BotSession(target, protocol, proxy, this, 10000);
        s.setFlag(BuiltinFlags.CLIENT_CONNECT_TIMEOUT, 10);
        s.setFlag(BuiltinFlags.READ_TIMEOUT, 30);
        s.setFlag(BuiltinFlags.ATTEMPT_SRV_RESOLVE, false);
        s.addListener(new SessionAdapter() {
            @Override
            public void connected(ConnectedEvent event) {
                Bot.this.worker.execute(() -> {
                    if (g == Bot.this.gen) {
                        Bot.this.connected(s, target, isTransfer);
                    }
                });
            }

            @Override
            public void packetReceived(Session session, Packet packet) {
                // kompresja musi być włączona od razu, zanim przyjdzie kolejny pakiet
                if (packet instanceof ClientboundLoginCompressionPacket p && p.getThreshold() >= 0) {
                    session.setCompression(new CompressionConfig(p.getThreshold(), new ZlibCompression(), false));
                }
                Bot.this.worker.execute(() -> {
                    if (g == Bot.this.gen && !Bot.this.stopping) {
                        Bot.this.safely(packet);
                    }
                });
            }

            @Override
            public void packetError(PacketErrorEvent event) {
                Throwable c = event.getCause();
                String what = event.getPacketClass() != null ? event.getPacketClass().getSimpleName() : "?";
                event.setSuppress(true);
                Bot.this.worker.execute(() -> {
                    if (Bot.this.brokenPackets.add(what)) {
                        Bot.this.log("Nie odczytano pakietu " + what + ": " + describe(c));
                    }
                });
            }

            @Override
            public void disconnected(DisconnectedEvent event) {
                Throwable cause = event.getCause();
                Bot.this.worker.execute(() -> Bot.this.closed(g, cause));
            }
        });
        this.session = s;
        this.connectedAt = 0L;
        s.connect(false);
    }

    private void connected(BotSession s, InetSocketAddress target, boolean isTransfer) {
        if (this.stopping) {
            this.closeSession();
            return;
        }
        Proxies.connected(this, s.entry());
        MinecraftProtocol protocol = s.getPacketProtocol();
        this.state = State.LOGIN;
        this.version++;
        s.switchInboundState(() -> protocol.setInboundState(ProtocolState.LOGIN));
        s.send(new ClientIntentionPacket(PROTOCOL, target.getHostName(), target.getPort(), isTransfer ? HandshakeIntent.TRANSFER : HandshakeIntent.LOGIN));
        s.switchOutboundState(() -> protocol.setOutboundState(ProtocolState.LOGIN));
        s.send(new ServerboundHelloPacket(this.name, this.uuid));
        this.log("Połączono, loguję jako " + this.name + "...");
    }

    /** Sesja się zamknęła (z błędem albo bez). */
    private void closed(int g, Throwable cause) {
        if (g != this.gen) {
            return;
        }
        if (this.transfer != null && !this.stopping) {
            this.connect();
            return;
        }
        if (!this.stopping) {
            this.log("Rozłączono: " + describe(cause));
        }
        this.finish();
    }

    private void failed(Exception e) {
        if (!this.stopping) {
            this.log("Rozłączono: " + describe(e));
        }
        this.finish();
    }

    private void finish() {
        if (this.finished) {
            return;
        }
        this.finished = true;
        this.closeSession();
        this.state = State.OFFLINE;
        this.packs.shutdown();
        this.version++;
    }

    public void disconnect() {
        if (!this.stopping) {
            this.stopping = true;
            this.log("Rozłączono bota.");
            this.worker.execute(() -> {
                BotSession s = this.session;
                if (s == null || !s.isConnected()) {
                    // jeszcze się nie połączył - zakończ od razu
                    this.gen++;
                    this.closeSession();
                    this.finish();
                } else {
                    this.closeSession();
                }
            });
        }
    }

    private void closeSession() {
        BotSession s = this.session;
        if (s != null) {
            try {
                s.disconnect(Component.text("bye"));
            } catch (Throwable ignored) {
            }
        }
    }

    static String[] parseAddress(String address) {
        String a = address.strip();
        String host = a;
        int port = 25565;
        if (a.startsWith("[")) {
            int end = a.indexOf(']');
            host = a.substring(1, end);
            if (end + 1 < a.length() && a.charAt(end + 1) == ':') {
                port = parsePort(a.substring(end + 2));
            }
        } else {
            int colon = a.lastIndexOf(':');
            if (colon > 0 && a.indexOf(':') == colon) {
                host = a.substring(0, colon);
                port = parsePort(a.substring(colon + 1));
            }
        }
        return new String[]{host.toLowerCase(Locale.ROOT), String.valueOf(port)};
    }

    private static int parsePort(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 25565;
        }
    }

    /** Jak ServerNameResolver w grze: rekord SRV (_minecraft._tcp), potem DNS. */
    private static InetSocketAddress resolve(String host, int port) throws Exception {
        if (port == 25565 && !host.matches("[0-9.]+") && !host.contains(":")) {
            try {
                Hashtable<String, String> env = new Hashtable<>();
                env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
                env.put("java.naming.provider.url", "dns:");
                env.put("com.sun.jndi.dns.timeout.retries", "1");
                Attribute srv = new InitialDirContext(env).getAttributes("_minecraft._tcp." + host, new String[]{"SRV"}).get("srv");
                if (srv != null) {
                    String[] p = srv.get().toString().split(" ", 4);
                    String h = p[3].endsWith(".") ? p[3].substring(0, p[3].length() - 1) : p[3];
                    return new InetSocketAddress(InetAddress.getByName(h), parsePort(p[2]));
                }
            } catch (Exception ignored) {
            }
        }
        return new InetSocketAddress(InetAddress.getByName(host), port);
    }

    // =====================================================================
    // wysyłanie
    // =====================================================================

    private boolean send(Packet p) {
        BotSession s = this.session;
        if (s == null || !s.isConnected()) {
            return false;
        }
        s.send(p);
        return true;
    }

    public void chat(String message) {
        String msg = message.strip();
        if (!msg.isEmpty()) {
            this.chatWhenAlive(msg, 0);
        }
    }

    /** Martwy gracz nie może pisać (serwer odpowiada "czat wyłączony") - czekamy na odrodzenie, max ~20 s. */
    private void chatWhenAlive(String msg, int tries) {
        if (this.dead && this.state == State.PLAY && tries < 40) {
            if (tries == 0) {
                this.log("Czekam na odrodzenie, potem wyślę: " + msg);
            }
            int g = this.gen;
            this.worker.schedule(() -> {
                if (g == this.gen) {
                    this.chatWhenAlive(msg, tries + 1);
                }
            }, 500L, TimeUnit.MILLISECONDS);
            return;
        }
        {
            this.worker.execute(() -> {
                if (this.state != State.PLAY) {
                    this.log("Bot nie jest jeszcze na serwerze.");
                } else {
                    boolean ok;
                    if (msg.startsWith("/")) {
                        ok = this.send(new ServerboundChatCommandPacket(msg.substring(1)));
                    } else {
                        ok = this.send(new ServerboundChatPacket(msg.length() > 256 ? msg.substring(0, 256) : msg,
                                System.currentTimeMillis(), ThreadLocalRandom.current().nextLong(), null, 0, new BitSet(20)));
                    }
                    this.log(ok ? "> " + msg : "Nie wysłano: brak połączenia");
                }
            });
        }
    }

    // =====================================================================
    // ekwipunek / GUI
    // =====================================================================

    public static boolean empty(ItemStack s) {
        return s == null || s.getAmount() <= 0;
    }

    static ItemStack withCount(ItemStack s, int count) {
        return count <= 0 ? null : new ItemStack(s.getId(), count, s.getDataComponentsPatch());
    }

    public Inventory inventory() {
        synchronized (this.invLock) {
            Window w = this.window == null ? null
                    : new Window(this.window.id(), this.window.type(), this.window.title(), this.window.slots() == null ? null : this.window.slots().clone());
            return new Inventory(this.player.clone(), w, this.cursor, this.selected, this.using);
        }
    }

    public void click(int slot, int button, boolean pickup) {
        this.action(() -> {
            Map<Integer, ItemStack> changed = new HashMap<>();
            int syncId;
            int rev;
            ItemStack carried;
            synchronized (this.invLock) {
                syncId = this.window != null ? this.window.id() : 0;
                rev = this.revision;
                if (pickup) {
                    this.predictPickup(slot, button, changed);
                }
                carried = this.cursor;
            }
            this.version++;
            this.send(new ServerboundContainerClickPacket(syncId, rev, slot,
                    pickup ? ContainerActionType.CLICK_ITEM : ContainerActionType.DROP_ITEM,
                    pickup ? (button == 0 ? ClickItemAction.LEFT_CLICK : ClickItemAction.RIGHT_CLICK)
                            : (button == 0 ? DropItemAction.DROP_FROM_SELECTED : DropItemAction.DROP_SELECTED_STACK),
                    carried, changed));
        });
    }

    /** Klik jak class_1713 w modzie: 0 PICKUP, 1 QUICK_MOVE (Shift), 2 SWAP (1-9 / 40 druga ręka), 3 CLONE, 4 THROW (Q), 6 PICKUP_ALL. */
    public void click(int slot, int button, int mode) {
        if (slot >= 0) {
            ItemStack it = null;
            synchronized (this.invLock) {
                ItemStack[] slots = this.window != null ? this.window.slots() : this.player;
                if (slots != null && slot < slots.length) {
                    it = slots[slot];
                }
            }
            String how = switch (mode) {
                case 1 -> "Shift+klik";
                case 2 -> "zamiana " + (button == 40 ? "z drugą ręką" : "z " + (button + 1));
                case 3 -> "środkowy";
                case 4 -> "wyrzuć";
                case 6 -> "dwuklik";
                default -> button == 1 ? "PPM" : "LPM";
            };
            this.log("[GUI] Klik " + how + ": slot " + slot + (empty(it) ? " (pusty)" : " - " + Text.strip(itemName(it, null))));
        }
        if (mode == 0 || mode == 4) {
            this.click(slot, button, mode == 0);
            return;
        }
        ContainerActionType type;
        ContainerAction param;
        switch (mode) {
            case 1 -> {
                type = ContainerActionType.SHIFT_CLICK_ITEM;
                param = button == 0 ? ShiftClickItemAction.LEFT_CLICK : ShiftClickItemAction.RIGHT_CLICK;
            }
            case 2 -> {
                type = ContainerActionType.MOVE_TO_HOTBAR_SLOT;
                param = button == 40 ? MoveToHotbarAction.OFF_HAND : MoveToHotbarAction.from(Math.max(0, Math.min(8, button)));
            }
            case 3 -> {
                type = ContainerActionType.CREATIVE_GRAB_MAX_STACK;
                param = CreativeGrabAction.GRAB;
            }
            case 6 -> {
                type = ContainerActionType.FILL_STACK;
                param = FillStackAction.FILL;
            }
            default -> {
                return;
            }
        }
        this.action(() -> {
            int syncId;
            int rev;
            ItemStack carried;
            synchronized (this.invLock) {
                syncId = this.window != null ? this.window.id() : 0;
                rev = this.revision;
                carried = this.cursor;
            }
            this.version++;
            this.send(new ServerboundContainerClickPacket(syncId, rev, slot, type, param, carried, new HashMap<>()));
        });
    }

    private static int maxStack(ItemStack s) {
        Integer m = s.getDataComponentsPatch() == null ? null : s.getDataComponentsPatch().get(DataComponentTypes.MAX_STACK_SIZE);
        return m != null ? m : 64;
    }

    private static boolean sameItem(ItemStack a, ItemStack b) {
        return a.getId() == b.getId() && java.util.Objects.equals(a.getDataComponentsPatch(), b.getDataComponentsPatch());
    }

    private void predictPickup(int slot, int button, Map<Integer, ItemStack> changed) {
        if (slot == -999) {
            if (!empty(this.cursor)) {
                this.cursor = button == 0 ? null : withCount(this.cursor, this.cursor.getAmount() - 1);
            }
            return;
        }
        ItemStack[] slots = this.window != null ? this.window.slots() : this.player;
        if (slots != null && slot >= 0 && slot < slots.length) {
            ItemStack s = slots[slot];
            ItemStack c = this.cursor;
            ItemStack newSlot;
            ItemStack newCursor;
            if (empty(c)) {
                if (empty(s)) {
                    return;
                }
                int take = button == 0 ? s.getAmount() : (s.getAmount() + 1) / 2;
                newCursor = withCount(s, take);
                newSlot = withCount(s, s.getAmount() - take);
            } else if (empty(s)) {
                int put = button == 0 ? c.getAmount() : 1;
                newSlot = withCount(c, put);
                newCursor = withCount(c, c.getAmount() - put);
            } else if (sameItem(s, c)) {
                int put = Math.min(maxStack(s) - s.getAmount(), button == 0 ? c.getAmount() : 1);
                if (put <= 0) {
                    return;
                }
                newSlot = withCount(s, s.getAmount() + put);
                newCursor = withCount(c, c.getAmount() - put);
            } else {
                newSlot = c;
                newCursor = s;
            }
            slots[slot] = newSlot;
            this.cursor = newCursor;
            changed.put(slot, newSlot);
            if (this.window != null && slots.length >= 36 && slot >= slots.length - 36) {
                this.player[9 + slot - (slots.length - 36)] = newSlot;
            }
        }
    }

    public void closeWindow() {
        this.action(() -> {
            int id;
            synchronized (this.invLock) {
                if (this.window == null) {
                    return;
                }
                id = this.window.id();
                this.window = null;
            }
            this.version++;
            this.send(new ServerboundContainerClosePacket(id));
            this.log("[GUI] Zamknięto okno.");
        });
    }

    public void select(int slot) {
        this.action(() -> {
            synchronized (this.invLock) {
                if (this.selected == slot) {
                    return;
                }
                this.selected = slot;
            }
            this.version++;
            this.send(new ServerboundSetCarriedItemPacket(slot));
        });
    }

    public void useItem() {
        this.action(() -> {
            this.send(new ServerboundUseItemPacket(Hand.MAIN_HAND, ++this.sequence, this.body.yaw, this.body.pitch));
            this.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
            this.log("[Akcja] PPM: " + this.heldName());
        });
    }

    public void swing() {
        this.action(() -> {
            this.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
            this.log("[Akcja] LPM: " + this.heldName());
        });
    }

    public void holdUse(boolean hold) {
        this.action(() -> {
            if (hold) {
                this.send(new ServerboundUseItemPacket(Hand.MAIN_HAND, ++this.sequence, this.body.yaw, this.body.pitch));
                this.log("[Akcja] Trzyma PPM: " + this.heldName());
            } else {
                this.send(new ServerboundPlayerActionPacket(PlayerAction.RELEASE_USE_ITEM, Vector3i.ZERO, Direction.DOWN, 0));
                this.log("[Akcja] Puścił PPM.");
            }
            synchronized (this.invLock) {
                this.using = hold;
            }
            this.version++;
        });
    }

    public void drop(boolean all) {
        this.action(() -> {
            String held = this.heldName();
            this.send(new ServerboundPlayerActionPacket(all ? PlayerAction.DROP_ITEM_STACK : PlayerAction.DROP_ITEM, Vector3i.ZERO, Direction.DOWN, 0));
            synchronized (this.invLock) {
                ItemStack stack = this.player[36 + this.selected];
                ItemStack left = !all && !empty(stack) && stack.getAmount() > 1 ? withCount(stack, stack.getAmount() - 1) : null;
                this.player[36 + this.selected] = left;
                if (this.window != null && this.window.slots() != null && this.window.slots().length >= 36) {
                    this.window.slots()[this.window.slots().length - 9 + this.selected] = left;
                }
            }
            this.version++;
            this.log("[Akcja] Wyrzucił: " + held);
        });
    }

    public void throwAll() {
        this.action(() -> {
            int open;
            synchronized (this.invLock) {
                open = this.window != null ? this.window.id() : -1;
                this.window = null;
            }
            if (open >= 0) {
                this.version++;
                this.send(new ServerboundContainerClosePacket(open));
            }
            List<Integer> slots = new ArrayList<>();
            boolean carrying;
            synchronized (this.invLock) {
                for (int i = 5; i < 46; i++) {
                    if (!empty(this.player[i])) {
                        slots.add(i);
                    }
                }
                carrying = !empty(this.cursor);
            }
            if (slots.isEmpty() && !carrying) {
                this.log("[Akcja] Ekwipunek jest pusty.");
            } else {
                this.log("[Akcja] Wyrzucam cały ekwipunek (" + slots.size() + " stacków).");
                int g = this.gen;
                long delay = ThreadLocalRandom.current().nextLong(150L, 300L);
                if (carrying) {
                    this.worker.schedule(() -> this.throwSlot(g, -999), delay, TimeUnit.MILLISECONDS);
                    delay += ThreadLocalRandom.current().nextLong(60L, 140L);
                }
                for (int s : slots) {
                    this.worker.schedule(() -> this.throwSlot(g, s), delay, TimeUnit.MILLISECONDS);
                    delay += ThreadLocalRandom.current().nextLong(60L, 140L);
                }
            }
        });
    }

    private void throwSlot(int g, int slot) {
        if (g == this.gen && this.state == State.PLAY) {
            Map<Integer, ItemStack> changed = new HashMap<>();
            int rev;
            ItemStack carried;
            synchronized (this.invLock) {
                if (this.window != null) {
                    return;
                }
                if (slot == -999) {
                    if (empty(this.cursor)) {
                        return;
                    }
                    this.cursor = null;
                } else {
                    if (empty(this.player[slot])) {
                        return;
                    }
                    this.player[slot] = null;
                    changed.put(slot, null);
                }
                rev = this.revision;
                carried = this.cursor;
            }
            this.version++;
            this.send(slot == -999
                    ? new ServerboundContainerClickPacket(0, rev, -999, ContainerActionType.CLICK_ITEM, ClickItemAction.LEFT_CLICK, carried, changed)
                    : new ServerboundContainerClickPacket(0, rev, slot, ContainerActionType.DROP_ITEM, DropItemAction.DROP_SELECTED_STACK, carried, changed));
        }
    }

    private String heldName() {
        synchronized (this.invLock) {
            ItemStack stack = this.player[36 + this.selected];
            return empty(stack) ? "pusta ręka" : itemName(stack, null) + (stack.getAmount() > 1 ? " x" + stack.getAmount() : "");
        }
    }

    /** Nazwa przedmiotu jak ItemStack.getHoverName().getString(). */
    public static String itemName(ItemStack s, Map<String, String> extra) {
        if (empty(s)) {
            return "";
        }
        var c = s.getDataComponentsPatch();
        Component name = c == null ? null : c.get(DataComponentTypes.CUSTOM_NAME);
        if (name == null && c != null) {
            name = c.get(DataComponentTypes.ITEM_NAME);
        }
        if (name != null) {
            return Text.plain(name, extra);
        }
        String id = McData.item(s.getId());
        String key = Text.base().containsKey("item.minecraft." + id) ? "item.minecraft." + id : "block.minecraft." + id;
        return Text.plain(Component.translatable(key), extra);
    }

    public static String itemId(ItemStack s) {
        return empty(s) ? null : McData.item(s.getId());
    }

    private void action(Action a) {
        this.worker.execute(() -> {
            if (this.state == State.PLAY && this.registries) {
                try {
                    a.run();
                } catch (Exception e) {
                    this.log("Nie wysłano: " + describe(e));
                }
            }
        });
    }

    private void resetInventory() {
        synchronized (this.invLock) {
            this.player = new ItemStack[46];
            this.window = null;
            this.cursor = null;
            this.using = false;
        }
        this.version++;
    }

    // =====================================================================
    // obsługa pakietów
    // =====================================================================

    private void safely(Packet p) {
        try {
            this.handle(p);
        } catch (Exception e) {
            if (this.brokenPackets.add(p.getClass().getSimpleName())) {
                this.log("Nie odczytano pakietu " + p.getClass().getSimpleName() + ": " + describe(e));
            }
        }
    }

    private void handle(Packet p) throws Exception {
        switch (this.state) {
            case LOGIN -> this.login(p);
            case CONFIG -> this.config(p);
            case PLAY -> this.play(p);
            default -> {
            }
        }
    }

    private void login(Packet packet) throws Exception {
        BotSession s = this.session;
        if (packet instanceof ClientboundLoginDisconnectPacket p) {
            this.kicked(p.getReason());
        } else if (packet instanceof ClientboundHelloPacket) {
            this.log("Serwer wymaga konta premium (szyfrowanie) - bot z dowolnym nickiem tu nie wejdzie.");
            this.stopping = true;
            this.closeSession();
        } else if (packet instanceof ClientboundLoginFinishedPacket p) {
            GameProfile profile = p.getProfile();
            this.log("Zalogowano jako " + profile.getName() + " (" + profile.getId() + ")");
            MinecraftProtocol protocol = s.getPacketProtocol();
            s.switchInboundState(() -> protocol.setInboundState(ProtocolState.CONFIGURATION));
            s.send(new ServerboundLoginAcknowledgedPacket());
            s.switchOutboundState(() -> protocol.setOutboundState(ProtocolState.CONFIGURATION));
            this.startConfig();
            this.state = State.CONFIG;
            this.version++;
            this.sendClientInfo();
        } else if (packet instanceof ClientboundLoginCompressionPacket p) {
            this.log("Kompresja włączona (" + p.getThreshold() + ")");
        } else if (packet instanceof ClientboundCustomQueryPacket p) {
            this.send(new ServerboundCustomQueryAnswerPacket(p.getMessageId(), null));
        } else if (packet instanceof ClientboundCookieRequestPacket p) {
            this.cookie(p.getKey());
        }
    }

    private void config(Packet packet) throws Exception {
        BotSession s = this.session;
        if (packet instanceof ClientboundCookieRequestPacket p) {
            this.cookie(p.getKey());
        } else if (packet instanceof ClientboundDisconnectPacket p) {
            this.kicked(p.getReason());
        } else if (packet instanceof ClientboundFinishConfigurationPacket) {
            this.registries = true;
            MinecraftProtocol protocol = s.getPacketProtocol();
            s.switchInboundState(() -> protocol.setInboundState(ProtocolState.GAME));
            s.send(new ServerboundFinishConfigurationPacket());
            s.switchOutboundState(() -> protocol.setOutboundState(ProtocolState.GAME));
            this.state = State.PLAY;
            this.version++;
            this.log("Konfiguracja zakończona, wchodzę do świata...");
        } else if (packet instanceof ClientboundKeepAlivePacket p) {
            this.send(new ServerboundKeepAlivePacket(p.getPingId()));
        } else if (packet instanceof ClientboundPingPacket p) {
            this.send(new ServerboundPongPacket(p.getId()));
        } else if (packet instanceof ClientboundRegistryDataPacket p) {
            String reg = p.getRegistry().asString();
            if (reg.equals("minecraft:chat_type")) {
                this.chatTypes.clear();
                for (RegistryEntry e : p.getEntries()) {
                    this.chatTypes.add(e.getId().asString());
                }
            } else if (reg.equals("minecraft:dimension_type")) {
                this.dimensionTypeIds.clear();
                for (RegistryEntry e : p.getEntries()) {
                    this.dimensionTypeIds.add(e.getId().asString());
                    if (e.getData() != null) {
                        this.dimensionTypes.put(e.getId().asString(), e.getData());
                    }
                }
            }
        } else if (packet instanceof ClientboundResourcePackPopPacket p) {
            this.packs.pop(p.getId());
        } else if (packet instanceof ClientboundResourcePackPushPacket p) {
            this.resourcePack(p);
        } else if (packet instanceof ClientboundStoreCookiePacket p) {
            this.cookies.put(p.getKey(), p.getPayload());
        } else if (packet instanceof ClientboundTransferPacket p) {
            this.transfer(p.getHost(), p.getPort());
        } else if (packet instanceof ClientboundSelectKnownPacks p) {
            // klient vanilla zna tylko minecraft:core w swojej wersji
            List<KnownPack> known = new ArrayList<>();
            for (KnownPack k : p.getKnownPacks()) {
                if ("minecraft".equals(k.getNamespace()) && "core".equals(k.getId()) && "1.21.4".equals(k.getVersion())) {
                    known.add(k);
                }
            }
            this.send(new ServerboundSelectKnownPacks(known));
        }
    }

    private void play(Packet packet) throws Exception {
        if (packet instanceof ClientboundBundlePacket b) {
            for (Packet sub : b.getPackets()) {
                this.play(sub);
            }
            return;
        }
        BotSession s = this.session;
        if (packet instanceof ClientboundAddEntityPacket p) {
            this.entities.spawn(p.getEntityId(), p.getUuid(), entityType(p.getType()), p.getX(), p.getY(), p.getZ());
        } else if (packet instanceof ClientboundBlockEntityDataPacket p) {
            if (this.world != null && (p.getType() == BlockEntityType.SIGN || p.getType() == BlockEntityType.HANGING_SIGN)) {
                Vector3i pos = p.getPosition();
                this.signData(pos.getX(), pos.getY(), pos.getZ(), p.getNbt());
            }
        } else if (packet instanceof ClientboundBlockUpdatePacket p) {
            if (this.world != null) {
                BlockChangeEntry e = p.getEntry();
                this.world.set(e.getPosition().getX(), e.getPosition().getY(), e.getPosition().getZ(), e.getBlock());
            }
        } else if (packet instanceof ClientboundChunkBatchFinishedPacket p) {
            this.batch.onBatchFinished(p.getBatchSize());
            this.send(new ServerboundChunkBatchReceivedPacket(this.batch.desired()));
        } else if (packet instanceof ClientboundChunkBatchStartPacket) {
            this.batch.onBatchStart();
        } else if (packet instanceof ClientboundContainerClosePacket) {
            this.finishSign();
            boolean had;
            synchronized (this.invLock) {
                had = this.window != null;
                this.window = null;
            }
            this.version++;
            if (had) {
                this.log("[GUI] Serwer zamknął okno.");
            }
            this.calm(20, 50);
            if (this.rulesClicked && !this.rulesDone) {
                this.rulesDone = true;
                this.log("[Bot] Regulamin zaakceptowany.");
            }
        } else if (packet instanceof ClientboundContainerSetContentPacket p) {
            ItemStack[] slots = p.getItems().clone();
            synchronized (this.invLock) {
                this.revision = p.getStateId();
                this.cursor = p.getCarriedItem();
                if (p.getContainerId() == 0) {
                    if (slots.length == 46) {
                        this.player = slots;
                    }
                } else if (this.window != null && this.window.id() == p.getContainerId()) {
                    this.window = new Window(this.window.id(), this.window.type(), this.window.title(), slots);
                    if (slots.length >= 36) {
                        System.arraycopy(slots, slots.length - 36, this.player, 9, 36);
                    }
                }
            }
            this.version++;
            this.afterSlots();
        } else if (packet instanceof ClientboundContainerSetSlotPacket p) {
            synchronized (this.invLock) {
                this.revision = p.getStateId();
                int slot = p.getSlot();
                if (p.getContainerId() == -1 && slot == -1) {
                    this.cursor = p.getItem();
                } else if (p.getContainerId() == 0 && slot >= 0 && slot < 46) {
                    this.player[slot] = p.getItem();
                } else if (this.window != null && this.window.id() == p.getContainerId() && this.window.slots() != null
                        && slot >= 0 && slot < this.window.slots().length) {
                    ItemStack[] slots = this.window.slots();
                    slots[slot] = p.getItem();
                    int base = slots.length - 36;
                    if (slots.length >= 36 && slot >= base) {
                        this.player[9 + slot - base] = p.getItem();
                    }
                }
            }
            this.version++;
            this.afterSlots();
        } else if (packet instanceof ClientboundCookieRequestPacket p) {
            this.cookie(p.getKey());
        } else if (packet instanceof ClientboundDisconnectPacket p) {
            this.kicked(p.getReason());
        } else if (packet instanceof ClientboundDisguisedChatPacket p) {
            Holder<ChatType> h = p.getChatType();
            if (!h.isId()) {
                String m = Text.plain(p.getMessage());
                this.log(m);
                this.watch(m);
                return;
            }
            this.log(this.decorate(h.id(), Text.plain(p.getName()), p.getTargetName() == null ? null : Text.plain(p.getTargetName()), Text.plain(p.getMessage())));
        } else if (packet instanceof ClientboundEntityPositionSyncPacket p) {
            Vector3d v = p.getPosition();
            this.entities.moveTo(p.getId(), v.getX(), v.getY(), v.getZ());
        } else if (packet instanceof ClientboundExplodePacket p) {
            Vector3d k = p.getPlayerKnockback();
            if (k != null) {
                this.body.vx += k.getX();
                this.body.vy += k.getY();
                this.body.vz += k.getZ();
            }
        } else if (packet instanceof ClientboundForgetLevelChunkPacket p) {
            if (this.world != null) {
                this.world.unload(p.getX(), p.getZ());
            }
        } else if (packet instanceof ClientboundGameEventPacket p) {
            if (p.getNotification() == GameEvent.LEVEL_CHUNKS_LOAD_START && this.loadStep == 0) {
                this.loadStep = 1;
            }
            if (p.getNotification() == GameEvent.CHANGE_GAMEMODE) {
                this.spectator = p.getValue() == GameMode.SPECTATOR;
            }
        } else if (packet instanceof ClientboundKeepAlivePacket p) {
            this.send(new ServerboundKeepAlivePacket(p.getPingId()));
        } else if (packet instanceof ClientboundLevelChunkWithLightPacket p) {
            if (this.world != null) {
                this.world.load(p.getX(), p.getZ(), p.getChunkData(), this.tickCount, this.positioned ? this.body.y : Double.NaN);
                for (BlockEntityInfo be : p.getBlockEntities()) {
                    if (be.getType() == BlockEntityType.SIGN || be.getType() == BlockEntityType.HANGING_SIGN) {
                        this.signData((p.getX() << 4) + be.getX(), be.getY(), (p.getZ() << 4) + be.getZ(), be.getNbt());
                    }
                }
            }
        } else if (packet instanceof ClientboundLoginPacket p) {
            this.entityId = p.getEntityId();
            this.enterWorld(p.getCommonPlayerSpawnInfo(), true);
            this.inWorld = true;
            if (!this.joined) {
                this.joined = true;
                this.connectedAt = System.currentTimeMillis();
                this.log("Bot " + this.name + " wszedł na serwer!");
            }
        } else if (packet instanceof ClientboundMoveEntityPosPacket p) {
            this.entities.moveBy(p.getEntityId(), p.getMoveX(), p.getMoveY(), p.getMoveZ());
        } else if (packet instanceof ClientboundMoveEntityPosRotPacket p) {
            this.entities.moveBy(p.getEntityId(), p.getMoveX(), p.getMoveY(), p.getMoveZ());
        } else if (packet instanceof ClientboundOpenScreenPacket p) {
            this.finishSign();
            synchronized (this.invLock) {
                this.window = new Window(p.getContainerId(), p.getType(), p.getTitle(), null);
                this.using = false;
                this.anvilTracked = null;
                this.anvilName = null;
            }
            this.version++;
            this.log("[GUI] Otwarto: " + Text.plain(p.getTitle()));
            if (this.trust) {
                this.trustWindow = p.getContainerId();
                this.trustWait = ThreadLocalRandom.current().nextInt(10, 16);
            }
        } else if (packet instanceof ClientboundOpenSignEditorPacket p) {
            this.openSign(p.getPosition(), p.isFrontText());
        } else if (packet instanceof ClientboundPingPacket p) {
            this.send(new ServerboundPongPacket(p.getId()));
        } else if (packet instanceof ClientboundPlayerAbilitiesPacket p) {
            this.body.flying = p.isFlying();
            this.body.flySpeed = p.getFlySpeed();
        } else if (packet instanceof ClientboundPlayerChatPacket p) {
            String message = p.getUnsignedContent() != null ? Text.plain(p.getUnsignedContent()) : p.getContent();
            Holder<ChatType> h = p.getChatType();
            if (!h.isId()) {
                this.log(message);
            } else {
                this.log(this.decorate(h.id(), Text.plain(p.getName()), p.getTargetName() == null ? null : Text.plain(p.getTargetName()), message));
            }
        } else if (packet instanceof ClientboundPlayerInfoRemovePacket p) {
            this.entities.playerRemove(p.getProfileIds());
        } else if (packet instanceof ClientboundPlayerInfoUpdatePacket p) {
            boolean add = p.getActions().contains(PlayerListEntryAction.ADD_PLAYER);
            boolean mode = p.getActions().contains(PlayerListEntryAction.UPDATE_GAME_MODE);
            for (PlayerListEntry e : p.getEntries()) {
                if (add && e.getProfile() != null) {
                    this.entities.playerName(e.getProfileId(), e.getProfile().getName());
                }
                if (mode) {
                    this.entities.playerMode(e.getProfileId(), e.getGameMode() == GameMode.SPECTATOR);
                    if (e.getProfileId().equals(this.uuid)) {
                        this.spectator = e.getGameMode() == GameMode.SPECTATOR;
                    }
                }
            }
        } else if (packet instanceof ClientboundPlayerPositionPacket p) {
            this.teleport(p);
        } else if (packet instanceof ClientboundPlayerRotationPacket p) {
            this.body.yaw = p.getYRot();
            this.body.pitch = p.getXRot();
            this.sendLook(false);
        } else if (packet instanceof ClientboundRemoveEntitiesPacket p) {
            for (int id : p.getEntityIds()) {
                this.entities.remove(id);
            }
        } else if (packet instanceof ClientboundResourcePackPopPacket p) {
            this.packs.pop(p.getId());
        } else if (packet instanceof ClientboundResourcePackPushPacket p) {
            this.resourcePack(p);
        } else if (packet instanceof ClientboundRespawnPacket p) {
            this.enterWorld(p.getCommonPlayerSpawnInfo(), false);
            this.dead = false;
            this.finishSign();
            synchronized (this.invLock) {
                this.window = null;
                this.using = false;
            }
            this.version++;
        } else if (packet instanceof ClientboundSectionBlocksUpdatePacket p) {
            if (this.world != null) {
                for (BlockChangeEntry e : p.getEntries()) {
                    this.world.set(e.getPosition().getX(), e.getPosition().getY(), e.getPosition().getZ(), e.getBlock());
                }
            }
        } else if (packet instanceof ClientboundSetActionBarTextPacket p) {
            String plain = Text.plain(p.getText());
            if (!plain.isBlank() && !plain.equals(this.actionBar)) {
                this.log("[Action bar] " + plain);
                this.watch(plain);
            }
            this.actionBar = plain;
        } else if (packet instanceof ClientboundSetCursorItemPacket p) {
            synchronized (this.invLock) {
                this.cursor = p.getContents();
            }
            this.version++;
        } else if (packet instanceof ClientboundSetEntityMotionPacket p) {
            if (p.getEntityId() == this.entityId) {
                this.body.vx = p.getMotionX();
                this.body.vy = p.getMotionY();
                this.body.vz = p.getMotionZ();
            }
        } else if (packet instanceof ClientboundSetHealthPacket p) {
            float health = p.getHealth();
            this.body.food = p.getFood();
            if (health <= 0.0F && !this.dead) {
                this.dead = true;
                this.log("Bot zginął - odradzam.");
                int g = this.gen;
                this.worker.schedule(() -> {
                    if (g == this.gen && this.dead && this.state == State.PLAY) {
                        this.send(new ServerboundClientCommandPacket(org.geysermc.mcprotocollib.protocol.data.game.ClientCommand.RESPAWN));
                    }
                }, ThreadLocalRandom.current().nextLong(1200L, 2600L), TimeUnit.MILLISECONDS);
            } else if (health > 0.0F) {
                this.dead = false;
            }
        } else if (packet instanceof ClientboundSetHeldSlotPacket p) {
            synchronized (this.invLock) {
                if (p.getSlot() >= 0 && p.getSlot() < 9) {
                    this.selected = p.getSlot();
                }
            }
            this.version++;
        } else if (packet instanceof ClientboundSetPlayerInventoryPacket p) {
            int i = p.getSlot();
            int slot = i < 9 ? 36 + i : (i < 36 ? i : (i < 40 ? 8 - (i - 36) : (i == 40 ? 45 : -1)));
            synchronized (this.invLock) {
                if (slot >= 0) {
                    this.player[slot] = p.getContents();
                }
            }
            this.version++;
        } else if (packet instanceof ClientboundSetPlayerTeamPacket p) {
            this.team(p);
        } else if (packet instanceof ClientboundSetSubtitleTextPacket p) {
            this.title("Podtytuł", p.getText());
        } else if (packet instanceof ClientboundSetTitleTextPacket p) {
            this.title("Tytuł", p.getText());
        } else if (packet instanceof ClientboundStartConfigurationPacket) {
            MinecraftProtocol protocol = s.getPacketProtocol();
            s.switchInboundState(() -> protocol.setInboundState(ProtocolState.CONFIGURATION));
            s.send(new ServerboundConfigurationAcknowledgedPacket());
            s.switchOutboundState(() -> protocol.setOutboundState(ProtocolState.CONFIGURATION));
            this.state = State.CONFIG;
            this.inWorld = false;
            this.world = null;
            this.positioned = false;
            this.authHold = 0L;
            this.entities.clearAll();
            this.finishSign();
            this.startConfig();
            this.resetInventory();
            this.log("Serwer przełącza bota (rekonfiguracja)...");
        } else if (packet instanceof ClientboundStoreCookiePacket p) {
            this.cookies.put(p.getKey(), p.getPayload());
        } else if (packet instanceof ClientboundSystemChatPacket p) {
            if (!p.isOverlay()) {
                String text = Text.plain(p.getContent());
                this.log(text);
                this.watch(text);
            }
        } else if (packet instanceof ClientboundTeleportEntityPacket p) {
            Entities.Mob m = this.entities.get(p.getId());
            if (m != null) {
                double[] next = absolute(m.x, m.y, m.z, 0, 0, 0, 0, 0, p.getPosition(), p.getDeltaMovement(), p.getYRot(), p.getXRot(), p.getRelatives());
                this.entities.moveTo(p.getId(), next[0], next[1], next[2]);
            }
        } else if (packet instanceof ClientboundTransferPacket p) {
            this.transfer(p.getHost(), p.getPort());
        } else if (packet instanceof ClientboundUpdateAttributesPacket p) {
            if (p.getEntityId() == this.entityId) {
                for (org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute a : p.getAttributes()) {
                    this.attribute(a);
                }
            }
        }
    }

    private static Map<String, Integer> entityIndex;

    private static int entityType(Object type) {
        if (entityIndex == null) {
            Map<String, Integer> m = new HashMap<>();
            for (int i = 0; i < McData.entityNames.length; i++) {
                m.put(McData.entityNames[i], i);
            }
            entityIndex = m;
        }
        return entityIndex.getOrDefault(String.valueOf(type).toLowerCase(Locale.ROOT), -1);
    }

    private void afterSlots() {
        this.checkAnvil();
        if (this.trustSlot()) {
            return;
        }
        this.checkRules();
    }

    private void team(ClientboundSetPlayerTeamPacket p) {
        String team = p.getTeamName();
        TeamAction action = p.getAction();
        if (action == TeamAction.REMOVE) {
            this.entities.teamRemove(team);
            return;
        }
        if (action == TeamAction.CREATE || action == TeamAction.UPDATE) {
            CollisionRule r = p.getCollisionRule();
            String rule = r == null ? "always" : switch (r) {
                case NEVER -> "never";
                case PUSH_OTHER_TEAMS -> "pushOtherTeams";
                case PUSH_OWN_TEAM -> "pushOwnTeam";
                default -> "always";
            };
            this.entities.teamRule(team, rule);
        }
        if ((action == TeamAction.CREATE || action == TeamAction.ADD_PLAYER) && p.getPlayers() != null) {
            this.entities.teamAdd(team, p.getPlayers());
        } else if (action == TeamAction.REMOVE_PLAYER && p.getPlayers() != null) {
            this.entities.teamRemovePlayers(team, p.getPlayers());
        }
    }

    private void signData(int x, int y, int z, NbtMap nbt) {
        if (nbt == null || nbt.isEmpty()) {
            return;
        }
        this.world.sign(x, y, z, signSide(nbt.getCompound("front_text")), signSide(nbt.getCompound("back_text")));
    }

    private String[] signSide(NbtMap side) {
        String[] out = {"", "", "", ""};
        if (side == null) {
            return out;
        }
        List<Object> msgs = side.getList("messages", org.cloudburstmc.nbt.NbtType.STRING) != null && !side.getList("messages", org.cloudburstmc.nbt.NbtType.STRING).isEmpty()
                ? new ArrayList<>(side.getList("messages", org.cloudburstmc.nbt.NbtType.STRING)) : rawList(side.get("messages"));
        for (int i = 0; i < 4 && i < msgs.size(); i++) {
            Object o = msgs.get(i);
            Component c = o instanceof String str ? Component.text(str) : Text.json(Nbt.toJson(o));
            out[i] = Text.plain(c, this.packs.language());
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> rawList(Object o) {
        return o instanceof NbtList<?> l ? new ArrayList<>((List<Object>) l) : List.of();
    }

    private void enterWorld(PlayerSpawnInfo info, boolean join) {
        int[] dim = this.dimensionHeight(info.getDimension());
        String dimName = info.getWorldName().asString();
        if (join || this.world == null || !dimName.equals(this.dimension)) {
            this.world = new World(dim[0], dim[1]);
        }
        this.dimension = dimName;
        this.spectator = info.getGameMode() == GameMode.SPECTATOR;
        this.entities.clearWorld();
        this.wander.reset();
        Wander.release(this.body);
        this.lastInput = new boolean[7];
        this.lastSprint = false;
        this.calm(40, 90);
        this.body.vx = this.body.vy = this.body.vz = 0.0;
        this.body.onGround = false;
        this.body.horizontalCollision = false;
        if (join) {
            this.body.x = this.body.y = this.body.z = 0.0;
            this.body.yaw = this.body.pitch = 0.0F;
            this.positioned = false;
            this.batch = new BatchSize();
        }
        this.lastX = this.body.x;
        this.lastY = this.body.y;
        this.lastZ = this.body.z;
        this.lastYaw = this.body.yaw;
        this.lastPitch = this.body.pitch;
        this.lastOnGround = false;
        this.lastHorizontal = false;
        this.sincePosition = 0;
        this.loadStep = 0;
        this.loaded = false;
        this.loadTicks = 60;
    }

    /** min_y i height typu wymiaru (z rejestru serwera albo wartości vanilla). */
    private int[] dimensionHeight(int typeId) {
        String id = typeId >= 0 && typeId < this.dimensionTypeIds.size() ? this.dimensionTypeIds.get(typeId) : "minecraft:overworld";
        NbtMap data = this.dimensionTypes.get(id);
        if (data != null && data.containsKey("min_y") && data.containsKey("height")) {
            return new int[]{data.getInt("min_y"), data.getInt("height")};
        }
        return switch (id) {
            case "minecraft:the_nether", "minecraft:the_end" -> new int[]{0, 256};
            default -> new int[]{-64, 384};
        };
    }

    /** PositionMoveRotation.calculateAbsolute. Zwraca {x,y,z,vx,vy,vz,yaw,pitch}. */
    static double[] absolute(double cx, double cy, double cz, double cvx, double cvy, double cvz, float cyaw, float cpitch,
                             Vector3d pos, Vector3d delta, float yRot, float xRot, List<PositionElement> rel) {
        double x = rel.contains(PositionElement.X) ? cx : 0.0;
        double y = rel.contains(PositionElement.Y) ? cy : 0.0;
        double z = rel.contains(PositionElement.Z) ? cz : 0.0;
        float yr0 = rel.contains(PositionElement.Y_ROT) ? cyaw : 0.0F;
        float xr0 = rel.contains(PositionElement.X_ROT) ? cpitch : 0.0F;
        float yr = yr0 + yRot;
        float xr = Mth.clamp(xr0 + xRot, -90.0F, 90.0F);
        double dx = cvx, dy = cvy, dz = cvz;
        if (rel.contains(PositionElement.ROTATE_DELTA)) {
            float ay = cyaw - yr;
            float ax = cpitch - xr;
            double a = ax * (Math.PI / 180.0);
            double f = Mth.cos(a), g = Mth.sin(a);
            double ny = dy * f + dz * g;
            double nz = dz * f - dy * g;
            dy = ny;
            dz = nz;
            double b = ay * (Math.PI / 180.0);
            f = Mth.cos(b);
            g = Mth.sin(b);
            double nx = dx * f + dz * g;
            nz = dz * f - dx * g;
            dx = nx;
            dz = nz;
        }
        double vx = rel.contains(PositionElement.DELTA_X) ? dx + delta.getX() : delta.getX();
        double vy = rel.contains(PositionElement.DELTA_Y) ? dy + delta.getY() : delta.getY();
        double vz = rel.contains(PositionElement.DELTA_Z) ? dz + delta.getZ() : delta.getZ();
        return new double[]{x + pos.getX(), y + pos.getY(), z + pos.getZ(), vx, vy, vz, yr, xr};
    }

    private void teleport(ClientboundPlayerPositionPacket p) {
        boolean first = !this.positioned;
        double[] n = absolute(this.body.x, this.body.y, this.body.z, this.body.vx, this.body.vy, this.body.vz, this.body.yaw, this.body.pitch,
                p.getPosition(), p.getDeltaMovement(), p.getYRot(), p.getXRot(), p.getRelatives());
        this.body.x = n[0];
        this.body.y = n[1];
        this.body.z = n[2];
        this.body.vx = n[3];
        this.body.vy = n[4];
        this.body.vz = n[5];
        this.body.yaw = (float) n[6];
        this.body.pitch = (float) n[7];
        this.send(new ServerboundAcceptTeleportationPacket(p.getId()));
        this.send(new ServerboundMovePlayerPosRotPacket(false, false, this.body.x, this.body.y, this.body.z, this.body.yaw, this.body.pitch));
        this.positioned = true;
        if (first) {
            this.log("Pozycja: " + this.position());
        } else if (this.body.forward != 0.0F || this.body.jumping) {
            this.wander.interrupt(this.body);
            this.calm(30, 60);
            long now = System.currentTimeMillis();
            this.setbacks.addLast(now);
            while (!this.setbacks.isEmpty() && now - this.setbacks.peekFirst() > 30000L) {
                this.setbacks.pollFirst();
            }
            if (this.setbacks.size() >= 4) {
                this.walkBanUntil = this.tickCount + 1200L;
                this.setbacks.clear();
                this.log("[Bot] Serwer kilka razy cofnął pozycję - przez minutę tylko się rozglądam.");
            }
        }
    }

    // =====================================================================
    // tick
    // =====================================================================

    /** Wołane co 50 ms przez {@link Bots}. */
    public void scheduleTick() {
        if (!this.tickQueued) {
            this.tickQueued = true;
            this.worker.execute(() -> {
                this.tickQueued = false;
                this.tick();
            });
        }
    }

    private void tick() {
        if (this.state == State.PLAY && this.inWorld && this.session != null && this.world != null) {
            this.tickCount++;
            if (!this.loaded) {
                this.loadTicks--;
            }
            if ((this.loaded || this.loadTicks <= 0) && this.positioned) {
                if (this.trust) {
                    this.trustClick();
                }
                if (this.free()) {
                    this.wander.tick(this.body, this.world);
                } else {
                    Wander.release(this.body);
                }
                if (this.tickCount < this.walkBanUntil) {
                    this.body.forward = 0.0F;
                    this.body.jumping = false;
                    this.body.sprinting = false;
                }
                if (!this.spectator) {
                    if (!this.dead && !this.body.climbing(this.world)) {
                        this.entities.pushes(this.body, this.name, this.spectator);
                    }
                    this.body.tick(this.world);
                }
                this.sendInput();
                this.sendMovement();
            }
            if (this.loadStep == 1) {
                int bx = Mth.floor(this.body.x);
                int by = Mth.floor(this.body.y);
                int bz = Mth.floor(this.body.z);
                if (this.world.outsideBuildHeight(by) || this.dead || this.tickCount - this.world.arrivedAt(bx, bz) >= 3L) {
                    this.loadStep = 2;
                }
            }
            if (this.loadStep == 2 && !this.loaded) {
                this.loaded = true;
                this.send(ServerboundPlayerLoadedPacket.INSTANCE);
            }
            this.send(ServerboundClientTickEndPacket.INSTANCE);
        }
    }

    private boolean free() {
        synchronized (this.invLock) {
            if (this.window != null) {
                return false;
            }
        }
        return !this.frozen && !this.dead && !this.trust && this.signEdit == null && this.tickCount >= this.calmUntil && this.tickCount >= this.authHold;
    }

    private void trustClick() {
        synchronized (this.invLock) {
            if (this.window != null || !this.registries) {
                return;
            }
        }
        if (--this.trustWait <= 0) {
            this.trustWait = ThreadLocalRandom.current().nextInt(5, 9);
            if (++this.trustClicks > 40) {
                this.trust = false;
                this.log("[Bot] Po 20 s klikania PPM nie otworzyło się żadne GUI - przestaję.");
            } else {
                this.send(new ServerboundUseItemPacket(Hand.MAIN_HAND, ++this.sequence, this.body.yaw, this.body.pitch));
            }
        }
    }

    private boolean trustSlot() {
        int slot = -1;
        String items = null;
        synchronized (this.invLock) {
            if (!this.trust || this.window == null || this.window.id() != this.trustWindow || this.window.slots() == null || this.window.slots().length == 0) {
                return false;
            }
            ItemStack[] slots = this.window.slots();
            int end = slots.length >= 36 ? slots.length - 36 : slots.length;
            for (int i = 0; i < end && slot < 0; i++) {
                if (!empty(slots[i]) && slots[i].getId() == McData.redDye) {
                    slot = i;
                }
            }
            if (slot >= 0) {
                this.trust = false;
            } else {
                if (this.trustListed) {
                    return false;
                }
                this.trustListed = true;
                StringBuilder sb = new StringBuilder();
                for (int ix = 0; ix < end; ix++) {
                    if (!empty(slots[ix])) {
                        sb.append(sb.isEmpty() ? "" : ", ").append(ix).append("=").append(McData.item(slots[ix].getId()));
                    }
                }
                items = sb.toString();
            }
        }
        if (slot < 0) {
            this.log("[Bot] W GUI nie ma czerwonego barwnika, czekam: " + items);
            return false;
        }
        this.click(slot, 0, true);
        this.log("[Bot] Klikam czerwony barwnik (slot " + slot + ").");
        return true;
    }

    private void calm(int min, int max) {
        this.calmUntil = Math.max(this.calmUntil, this.tickCount + ThreadLocalRandom.current().nextInt(min, max));
    }

    private void sendInput() {
        boolean[] input = {this.body.forward > 0.0F, this.body.forward < 0.0F, this.body.sideways > 0.0F, this.body.sideways < 0.0F,
                this.body.jumping, false, this.body.sprinting};
        if (!Arrays.equals(input, this.lastInput)) {
            this.lastInput = input;
            this.send(new ServerboundPlayerInputPacket(input[0], input[1], input[2], input[3], input[4], input[5], input[6]));
        }
    }

    private void attribute(org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute e) {
        double d = e.getValue();
        List<AttributeModifier> mods = e.getModifiers().stream().filter(m -> !m.getId().asString().equals("minecraft:sprinting")).toList();
        for (AttributeModifier m : mods) {
            if (m.getOperation() == ModifierOperation.ADD) {
                d += m.getAmount();
            }
        }
        double v = d;
        for (AttributeModifier m : mods) {
            if (m.getOperation() == ModifierOperation.ADD_MULTIPLIED_BASE) {
                v += d * m.getAmount();
            }
        }
        for (AttributeModifier m : mods) {
            if (m.getOperation() == ModifierOperation.ADD_MULTIPLIED_TOTAL) {
                v *= 1.0 + m.getAmount();
            }
        }
        AttributeType t = e.getType();
        String id = t.getIdentifier().asString();
        switch (id) {
            case "minecraft:movement_speed" -> this.body.speed = Mth.clamp(v, 0.0, 1024.0);
            case "minecraft:jump_strength" -> this.body.jumpStrength = Mth.clamp(v, 0.0, 32.0);
            case "minecraft:step_height" -> this.body.stepHeight = Mth.clamp(v, 0.0, 10.0);
            case "minecraft:gravity" -> this.body.gravity = Mth.clamp(v, -1.0, 1.0);
            default -> {
            }
        }
    }

    private void sendMovement() {
        if (this.body.sprinting != this.lastSprint) {
            this.lastSprint = this.body.sprinting;
            this.send(new ServerboundPlayerCommandPacket(this.entityId, this.lastSprint ? PlayerState.START_SPRINTING : PlayerState.STOP_SPRINTING));
        }
        double dx = this.body.x - this.lastX;
        double dy = this.body.y - this.lastY;
        double dz = this.body.z - this.lastZ;
        double dyaw = this.body.yaw - this.lastYaw;
        double dpitch = this.body.pitch - this.lastPitch;
        this.sincePosition++;
        boolean moved = dx * dx + dy * dy + dz * dz > 4.0E-8 || this.sincePosition >= 20;
        boolean rotated = dyaw != 0.0 || dpitch != 0.0;
        boolean og = this.body.onGround, hc = this.body.horizontalCollision;
        if (moved && rotated) {
            this.send(new ServerboundMovePlayerPosRotPacket(og, hc, this.body.x, this.body.y, this.body.z, this.body.yaw, this.body.pitch));
        } else if (moved) {
            this.send(new ServerboundMovePlayerPosPacket(og, hc, this.body.x, this.body.y, this.body.z));
        } else if (rotated) {
            this.sendLook(true);
        } else if (this.lastOnGround != og || this.lastHorizontal != hc) {
            this.send(new ServerboundMovePlayerStatusOnlyPacket(og, hc));
        }
        if (moved) {
            this.lastX = this.body.x;
            this.lastY = this.body.y;
            this.lastZ = this.body.z;
            this.sincePosition = 0;
        }
        if (rotated) {
            this.lastYaw = this.body.yaw;
            this.lastPitch = this.body.pitch;
        }
        this.lastOnGround = og;
        this.lastHorizontal = hc;
    }

    private void sendLook(boolean real) {
        boolean og = real && this.body.onGround;
        boolean hc = real && this.body.horizontalCollision;
        this.send(new ServerboundMovePlayerRotPacket(og, hc, this.body.yaw, this.body.pitch));
    }

    private void checkAnvil() {
        ItemStack stack;
        synchronized (this.invLock) {
            if (this.window == null || this.window.type() != ContainerType.ANVIL || this.window.slots() == null || this.window.slots().length == 0) {
                return;
            }
            stack = this.window.slots()[0];
            if (empty(stack) || !enchanted(stack) || sameStack(stack, this.anvilTracked)) {
                return;
            }
            this.anvilTracked = stack;
        }
        var c = stack.getDataComponentsPatch();
        String name = c != null && c.get(DataComponentTypes.CUSTOM_NAME) != null ? itemName(stack, this.packs.language()) : "";
        String clean = name.strip();
        if (clean.length() <= 50 && !clean.equals(this.anvilName)) {
            this.anvilName = clean;
            this.send(new ServerboundRenameItemPacket(name));
        }
    }

    private static boolean sameStack(ItemStack a, ItemStack b) {
        if (empty(a) || empty(b)) {
            return empty(a) && empty(b);
        }
        return a.getAmount() == b.getAmount() && sameItem(a, b);
    }

    private static boolean enchanted(ItemStack s) {
        var c = s.getDataComponentsPatch();
        if (c == null) {
            return false;
        }
        var e = c.get(DataComponentTypes.ENCHANTMENTS);
        var st = c.get(DataComponentTypes.STORED_ENCHANTMENTS);
        return e != null && !e.getEnchantments().isEmpty() || st != null && !st.getEnchantments().isEmpty();
    }

    private void openSign(Vector3i pos, boolean front) {
        String[][] sign = this.world == null ? null : this.world.sign(pos.getX(), pos.getY(), pos.getZ());
        if (sign != null) {
            this.finishSign();
            String[] text = front ? sign[0] : sign[1];
            this.signEdit = new SignEdit(pos, front, text.clone());
            this.log("[GUI] Otwarto edycję tabliczki.");
            int g = this.gen;
            this.signTimeout = this.worker.schedule(() -> {
                if (g == this.gen) {
                    this.finishSign();
                }
            }, ThreadLocalRandom.current().nextLong(3000L, 7000L), TimeUnit.MILLISECONDS);
        }
    }

    private void finishSign() {
        SignEdit edit = this.signEdit;
        if (edit != null) {
            this.signEdit = null;
            if (this.signTimeout != null) {
                this.signTimeout.cancel(false);
            }
            if (this.state == State.PLAY) {
                this.send(new ServerboundSignUpdatePacket(edit.pos(), edit.lines(), edit.front()));
            }
        }
    }

    private String decorate(int typeId, String sender, String target, String message) {
        String kind = typeId < this.chatTypes.size() ? this.chatTypes.get(typeId) : "minecraft:chat";
        return switch (kind) {
            case "minecraft:say_command" -> "[" + sender + "] " + message;
            case "minecraft:emote_command" -> "* " + sender + " " + message;
            case "minecraft:msg_command_incoming" -> sender + " szepcze do bota: " + message;
            case "minecraft:msg_command_outgoing" -> "Bot szepcze do " + (target == null ? "" : target) + ": " + message;
            case "minecraft:team_msg_command_incoming", "minecraft:team_msg_command_outgoing" ->
                    (target == null ? "" : target) + " <" + sender + "> " + message;
            default -> "<" + sender + "> " + message;
        };
    }

    private void title(String label, Component text) {
        String plain = Text.plain(text);
        if (!plain.isBlank()) {
            this.log("[" + label + "] " + plain);
            this.watch(plain);
        }
    }

    /** Reakcje na teksty serwera - 1:1 jak Bot.watch() w modzie. */
    private void watch(String text) {
        String plain = Text.strip(text);
        if (plain == null) {
            return;
        }
        String lower = plain.toLowerCase(Locale.ROOT);
        if (lower.contains("regulamin")) {
            this.rulesSeen = true;
        }
        if (lower.contains("trwa przenoszenie") && !this.frozen) {
            this.frozen = true;
            this.log("[Bot] Przenoszenie - od teraz bot stoi w miejscu.");
        }
        if (lower.contains("zweryfikowano czynnik zaufania") && !this.trust) {
            this.trust = true;
            this.trustClicks = 0;
            this.trustWindow = -1;
            this.trustWait = 0;
            this.trustListed = false;
            this.log("[Bot] Zweryfikowano - klikam PPM aż otworzy się GUI.");
        }
        if (lower.contains("pomyślnie") || lower.contains("zalogowan") || lower.contains("zarejestrowan")) {
            this.authHold = 0L;
        }
        if (!this.rulesClicked) {
            boolean register = lower.contains("/register");
            if (register || lower.contains("/login")) {
                this.authHold = Math.max(this.authHold, this.tickCount + 300L);
                long now = System.currentTimeMillis();
                if (this.authTries < 3 && now - this.lastAuth >= 10000L) {
                    this.lastAuth = now;
                    this.authTries++;
                    String code = null;
                    Matcher m = CODE.matcher(plain);
                    while (m.find()) {
                        code = m.group();
                    }
                    String pass = Bots.password;
                    String cmd = register ? "/register " + pass + " " + pass + (code != null ? " " + code : "") : "/login " + pass;
                    this.worker.schedule(() -> this.chat(cmd), 1800 + ThreadLocalRandom.current().nextInt(1600), TimeUnit.MILLISECONDS);
                }
            }
        }
    }

    private void checkRules() {
        Green.check(this);
        int slot = -1;
        int id;
        synchronized (this.invLock) {
            if (this.rulesClicked || this.window == null || this.window.slots() == null) {
                return;
            }
            ItemStack[] slots = this.window.slots();
            int end = slots.length >= 36 ? slots.length - 36 : slots.length;
            for (int i = 0; i < end && slot < 0; i++) {
                if (Accept.test(slots[i])) {
                    slot = i;
                }
            }
            if (slot < 0) {
                return;
            }
            id = this.window.id();
            this.rulesClicked = true;
        }
        int s = slot;
        this.log("[Bot] Akceptuję regulamin...");
        this.worker.schedule(() -> this.clickRules(id, s), 1100 + ThreadLocalRandom.current().nextInt(1200), TimeUnit.MILLISECONDS);
    }

    private void clickRules(int id, int slot) {
        synchronized (this.invLock) {
            if (this.window == null || this.window.id() != id) {
                return;
            }
        }
        this.click(slot, 0, true);
        this.worker.schedule(() -> {
            synchronized (this.invLock) {
                if (this.window == null || this.window.id() != id || ++this.rulesTries >= 1) {
                    return;
                }
            }
            this.clickRules(id, slot);
        }, 3000L, TimeUnit.MILLISECONDS);
    }

    private void resourcePack(ClientboundResourcePackPushPacket p) {
        this.log("Serwer wysłał paczkę zasobów" + (p.isRequired() ? " (wymaganą)" : "") + " - pobieram ją.");
        this.packs.push(p.getId(), p.getUrl(), p.getHash());
    }

    private void packStatus(UUID id, int status) {
        int g = this.gen;
        this.worker.execute(() -> {
            if (g == this.gen && (this.state == State.CONFIG || this.state == State.PLAY)) {
                ResourcePackStatus st = switch (status) {
                    case Packs.LOADED -> ResourcePackStatus.SUCCESSFULLY_LOADED;
                    case Packs.DECLINED -> ResourcePackStatus.DECLINED;
                    case Packs.FAILED_DOWNLOAD -> ResourcePackStatus.FAILED_DOWNLOAD;
                    case Packs.ACCEPTED -> ResourcePackStatus.ACCEPTED;
                    case Packs.DOWNLOADED -> ResourcePackStatus.DOWNLOADED;
                    default -> ResourcePackStatus.INVALID_URL;
                };
                this.send(new ServerboundResourcePackPacket(id, st));
                if (status == Packs.LOADED) {
                    this.log("Paczka zasobów wczytana.");
                }
                if (status == Packs.FAILED_DOWNLOAD) {
                    this.log("Nie udało się pobrać paczki zasobów.");
                }
            }
        });
    }

    private void cookie(Key key) {
        this.send(new ServerboundCookieResponsePacket(key, this.cookies.get(key)));
    }

    private void transfer(String host, int port) {
        this.transfer = new String[]{host, String.valueOf(port)};
        this.gen++;
        this.closeSession();
        int g = this.gen;
        // stara sesja zgłosi zamknięcie ze starym gen - łączymy od razu
        this.worker.execute(() -> {
            if (g == this.gen && this.transfer != null && !this.stopping) {
                this.connect();
            }
        });
    }

    private void startConfig() {
        this.registries = false;
    }

    private void sendClientInfo() {
        byte[] brand = "vanilla".getBytes(StandardCharsets.UTF_8);
        byte[] data = new byte[brand.length + 1];
        data[0] = (byte) brand.length;
        System.arraycopy(brand, 0, data, 1, brand.length);
        this.send(new ServerboundCustomPayloadPacket(Key.key("minecraft", "brand"), data));
        this.send(new ServerboundClientInformationPacket(Text.language, Bots.viewDistance, ChatVisibility.FULL, true,
                Arrays.asList(SkinPart.values()), HandPreference.RIGHT_HAND, false, true, ParticleStatus.ALL));
    }

    private void kicked(Component reason) {
        this.log("Wyrzucono z serwera: " + Text.plain(reason));
        this.stopping = true;
        this.closeSession();
    }

    static String describe(Throwable e) {
        if (e == null) {
            return "serwer zamknął połączenie";
        }
        Throwable root = e;
        while ((root instanceof io.netty.handler.codec.DecoderException || root instanceof io.netty.handler.codec.EncoderException
                || root.getClass().getName().endsWith("CompletionException")) && root.getCause() != null) {
            root = root.getCause();
        }
        if (root instanceof SocketTimeoutException || root instanceof ReadTimeoutException || root instanceof WriteTimeoutException) {
            return "przekroczono czas oczekiwania";
        } else if (root instanceof EOFException) {
            return "serwer zamknął połączenie";
        } else if (root instanceof UnknownHostException) {
            return root.getMessage() != null && root.getMessage().startsWith("nie znaleziono") ? root.getMessage() : "nieznany host";
        } else if (root instanceof ConnectException) {
            return "nie można połączyć (" + root.getMessage() + ")";
        }
        String msg = root.getMessage();
        if (msg != null && root instanceof IOException) {
            // Netty (epoll / Windows) podaje komunikaty systemu - sprowadzamy je do tych z java.net.Socket
            String l = msg.toLowerCase(Locale.ROOT);
            if (l.contains("connection reset") || l.contains("forcibly closed") || l.contains("gwałtownie zamknięte")) {
                return "Connection reset";
            }
            if (l.contains("broken pipe")) {
                return "Broken pipe";
            }
            if (l.contains("connection abort") || l.contains("aborted by the software") || l.contains("przerwane przez oprogramowanie")) {
                return "Software caused connection abort";
            }
        }
        return msg == null ? root.getClass().getSimpleName() : msg;
    }

    public void log(String text) {
        long now = System.currentTimeMillis();
        synchronized (this.lines) {
            this.lines.add(new Line(now, text));
            if (this.lines.size() > MAX_LINES) {
                this.lines.subList(0, this.lines.size() - MAX_LINES).clear();
            }
        }
        this.version++;
        writeFile(now, this.name, text);
    }

    private static final java.time.format.DateTimeFormatter TIME = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static void writeFile(long time, String name, String line) {
        synchronized (Bot.class) {
            try {
                if (file == null) {
                    Path path = Paths.data().resolve("logs").resolve("easybot.log");
                    Files.createDirectories(path.getParent());
                    file = Files.newBufferedWriter(path, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                    // zapis na dysk co sekundę zamiast po każdej linii (setki botów = tysiące linii)
                    Worker.TIMER.scheduleWithFixedDelay(Bot::flushFile, 1L, 1L, TimeUnit.SECONDS);
                }
                String ts = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(time), java.time.ZoneId.systemDefault()).format(TIME);
                file.write("[" + ts + "] [" + name + "] " + line.replace("\n", "\n    "));
                file.newLine();
            } catch (IOException ignored) {
            }
        }
    }

    public static void flushFile() {
        synchronized (Bot.class) {
            try {
                if (file != null) {
                    file.flush();
                }
            } catch (IOException ignored) {
            }
        }
    }

    private interface Action {
        void run() throws Exception;
    }

    /** ChunkBatchSizeCalculator z gry. */
    private static final class BatchSize {
        private double aggregatedNanosPerChunk = 2000000.0;
        private int oldSamplesWeight = 1;
        private volatile long start = System.nanoTime();

        void onBatchStart() {
            this.start = System.nanoTime();
        }

        void onBatchFinished(int size) {
            if (size > 0) {
                double d = System.nanoTime() - this.start;
                double e = d / size;
                double f = Mth.clamp(e, this.aggregatedNanosPerChunk / 3.0, this.aggregatedNanosPerChunk * 3.0);
                this.aggregatedNanosPerChunk = (this.aggregatedNanosPerChunk * this.oldSamplesWeight + f) / (this.oldSamplesWeight + 1);
                this.oldSamplesWeight = Math.min(49, this.oldSamplesWeight + 1);
            }
        }

        float desired() {
            return (float) (7000000.0 / this.aggregatedNanosPerChunk);
        }
    }

    public record Inventory(ItemStack[] player, Window window, ItemStack cursor, int selected, boolean using) {
    }

    public record Line(long time, String text) {
    }

    private record SignEdit(Vector3i pos, boolean front, String[] lines) {
    }

    public enum State {
        CONNECTING("Łączenie"),
        LOGIN("Logowanie"),
        CONFIG("Konfiguracja"),
        PLAY("Na serwerze"),
        OFFLINE("Offline");

        public final String label;

        State(String label) {
            this.label = label;
        }
    }

    public record Window(int id, ContainerType type, Component title, ItemStack[] slots) {
    }
}
