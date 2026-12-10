package pl.customstructures;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

/**
 * /struktury – lista najbliższych struktur (tylko z uprawnieniem customstructures.admin).
 * Bez uprawnienia komenda jest niewidoczna w podpowiedziach, a serwer odpowiada
 * standardowym komunikatem o nieznanej komendzie (wymaganie Brigadiera).
 */
public final class StrukturyCommand {

    private final CustomStructuresPlugin plugin;

    public StrukturyCommand(CustomStructuresPlugin plugin) {
        this.plugin = plugin;
    }

    private static boolean allowed(CommandSourceStack source) {
        return source.getSender().hasPermission(CustomStructuresPlugin.ADMIN_PERMISSION);
    }

    public void register(Commands commands) {
        commands.register(
                Commands.literal("struktury")
                        .requires(StrukturyCommand::allowed)
                        .executes(this::list)
                        .then(Commands.literal("tp")
                                .then(Commands.argument("x", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(this::teleport))))
                        .then(Commands.literal("przeladuj")
                                .executes(this::reload))
                        .build(),
                "Lista najbliższych niestandardowych struktur (admin)",
                List.of());
    }

    private Player playerOf(CommandSourceStack source) {
        Entity executor = source.getExecutor();
        if (executor instanceof Player p) return p;
        if (source.getSender() instanceof Player p) return p;
        return null;
    }

    private int list(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        Messages msg = plugin.messages();
        Player player = playerOf(ctx.getSource());
        if (player == null) {
            sender.sendMessage(msg.prefixed("tylko-gracz"));
            return 0;
        }
        UUID id = player.getUniqueId();
        if (plugin.locator().isSearching(id)) {
            sender.sendMessage(msg.prefixed("juz-szukam"));
            return 0;
        }
        Location origin = player.getLocation();
        int typeCount = plugin.locator().customStructures().size();
        if (typeCount == 0) {
            sender.sendMessage(msg.prefixed("brak-datapacka",
                    Placeholder.unparsed("ns", plugin.locator().namespace())));
            return 0;
        }
        String radiusBlocks = String.valueOf(plugin.getConfig().getInt("szukanie.promien-chunkow", 100) * 16);
        sender.sendMessage(msg.prefixed("szukanie",
                Placeholder.unparsed("promien", String.valueOf(plugin.getConfig().getInt("szukanie.promien-chunkow", 100) * 16))));

        plugin.locator().search(id, origin, results -> {
            if (!player.isOnline()) return;
            if (results.isEmpty()) {
                player.sendMessage(msg.prefixed("brak-struktur",
                        Placeholder.unparsed("ilosc", String.valueOf(typeCount)),
                        Placeholder.unparsed("promien", radiusBlocks),
                        Placeholder.unparsed("swiat", origin.getWorld().getName())));
                return;
            }
            player.sendMessage(msg.prefixed("naglowek",
                    Placeholder.unparsed("ilosc", String.valueOf(results.size())),
                    Placeholder.unparsed("swiat", origin.getWorld().getName())));
            int nr = 1;
            for (StructureLocator.Found f : results) {
                String tpCommand = "/struktury tp " + f.x() + " " + f.z();
                Component button = msg.get("przycisk-tp")
                        .clickEvent(ClickEvent.runCommand(tpCommand))
                        .hoverEvent(HoverEvent.showText(msg.get("przycisk-tp-opis",
                                Placeholder.unparsed("x", String.valueOf(f.x())),
                                Placeholder.unparsed("z", String.valueOf(f.z())))));
                player.sendMessage(msg.get("wpis",
                        Placeholder.unparsed("nr", String.valueOf(nr++)),
                        Placeholder.unparsed("nazwa", plugin.locator().displayName(f.key())),
                        Placeholder.unparsed("id", f.key().asString()),
                        Placeholder.unparsed("x", String.valueOf(f.x())),
                        Placeholder.unparsed("z", String.valueOf(f.z())),
                        Placeholder.unparsed("odleglosc", String.valueOf(f.distance())),
                        Placeholder.component("tp", button)));
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    private int teleport(CommandContext<CommandSourceStack> ctx) {
        Player player = playerOf(ctx.getSource());
        if (player == null) {
            ctx.getSource().getSender().sendMessage(plugin.messages().prefixed("tylko-gracz"));
            return 0;
        }
        int x = IntegerArgumentType.getInteger(ctx, "x");
        int z = IntegerArgumentType.getInteger(ctx, "z");
        World world = player.getWorld();
        world.getChunkAtAsync(x >> 4, z >> 4).thenAccept(chunk -> {
            if (!player.isOnline()) return;
            int y = safeY(world, x, z);
            player.teleportAsync(new Location(world, x + 0.5, y, z + 0.5, player.getYaw(), player.getPitch()))
                    .thenAccept(ok -> {
                        if (ok) {
                            player.sendMessage(plugin.messages().prefixed("teleport",
                                    Placeholder.unparsed("x", String.valueOf(x)),
                                    Placeholder.unparsed("y", String.valueOf(y)),
                                    Placeholder.unparsed("z", String.valueOf(z))));
                        }
                    });
        });
        return Command.SINGLE_SUCCESS;
    }

    /** Bezpieczna wysokość: w światach z sufitem (Nether) szuka wolnego miejsca pod sufitem. */
    private static int safeY(World world, int x, int z) {
        if (!world.hasCeiling()) {
            return world.getHighestBlockYAt(x, z) + 1;
        }
        int top = Math.min(world.getMaxHeight() - 1, world.getLogicalHeight() - 2);
        for (int y = top; y > world.getMinHeight() + 1; y--) {
            Block feet = world.getBlockAt(x, y, z);
            Block head = feet.getRelative(0, 1, 0);
            Block ground = feet.getRelative(0, -1, 0);
            if (feet.isPassable() && head.isPassable() && ground.getType().isSolid()
                    && ground.getType() != Material.LAVA && feet.getType() != Material.LAVA) {
                return y;
            }
        }
        return world.getHighestBlockYAt(x, z) + 1;
    }

    private int reload(CommandContext<CommandSourceStack> ctx) {
        plugin.reloadAll();
        ctx.getSource().getSender().sendMessage(plugin.messages().prefixed("przeladowano"));
        return Command.SINGLE_SUCCESS;
    }
}
