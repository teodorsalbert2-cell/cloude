package pl.powodz;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import net.minecraft.world.rule.GameRule;
import net.minecraft.world.rule.GameRuleCategory;

public class PowodzMod implements ModInitializer {
    public static final String ID = "powodz";

    /** Włącza skończoną fizykę wody i deszcz podnoszący wodę. */
    public static final GameRule<Boolean> FIZYKA = GameRuleBuilder.forBoolean(true)
            .category(GameRuleCategory.UPDATES).buildAndRegister(Identifier.of(ID, "fizyka"));
    /** Ile kropel (po 1/8 bloku) spada na tick wokół każdego gracza podczas deszczu (burza = 3x). */
    public static final GameRule<Integer> DESZCZ = liczbowa("deszcz", 8, 0, 1000);
    /** Ile miejsc na tick odparowuje (traci 1/8) przy ładnej pogodzie. 0 = woda nie paruje. */
    public static final GameRule<Integer> PAROWANIE = liczbowa("parowanie", 2, 0, 1000);
    /** Promień wokół gracza, w którym pada deszcz i paruje woda. */
    public static final GameRule<Integer> PROMIEN = liczbowa("promien", 64, 1, 128);

    /** Ile prób wypłukania bloku na tick wokół gracza podczas burzy (tylko przy rzekach). 0 = wyłączone. */
    public static final GameRule<Integer> EROZJA = liczbowa("erozja", 10, 0, 1000);
    /** Kiedy woda w rzece jest brązowa: 0 = przy burzy, 1 = zawsze, 2 = nigdy. */
    public static final GameRule<Integer> BLOTO = liczbowa("bloto", 0, 0, 2);

    private static GameRule<Integer> liczbowa(String nazwa, int domyslnie, int min, int max) {
        return GameRuleBuilder.forInteger(domyslnie).range(min, max)
                .category(GameRuleCategory.UPDATES).buildAndRegister(Identifier.of(ID, nazwa));
    }

    /** Odczyt wartości gamerule (od 1.21.11 reguły są wspólne dla serwera). */
    public static <T> T regula(MinecraftServer server, GameRule<T> r) {
        return server.getOverworld().getGameRules().getValue(r);
    }

    public static <T> void ustawRegule(MinecraftServer server, GameRule<T> r, T wartosc) {
        server.getOverworld().getGameRules().setValue(r, wartosc, server);
    }

    private static final RegistryKey<Block> ODPLYW_KLUCZ = RegistryKey.of(RegistryKeys.BLOCK, Identifier.of(ID, "odplyw"));
    private static final RegistryKey<Item> ODPLYW_ITEM_KLUCZ = RegistryKey.of(RegistryKeys.ITEM, Identifier.of(ID, "odplyw"));

    public static final Block ODPLYW = Registry.register(Registries.BLOCK, ODPLYW_KLUCZ,
            new OdplywBlock(AbstractBlock.Settings.create().registryKey(ODPLYW_KLUCZ).mapColor(MapColor.IRON_GRAY)
                    .strength(3.0f, 6.0f).requiresTool().sounds(BlockSoundGroup.METAL)));
    public static final Item ODPLYW_ITEM = Registry.register(Registries.ITEM, ODPLYW_ITEM_KLUCZ,
            new BlockItem(ODPLYW, new Item.Settings().registryKey(ODPLYW_ITEM_KLUCZ).useBlockPrefixedTranslationKey()));

    @Override
    public void onInitialize() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.REDSTONE).register(e -> e.add(ODPLYW_ITEM));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.FUNCTIONAL).register(e -> e.add(ODPLYW_ITEM));
        GameRuleEvents.changeCallback(BLOTO).register((wartosc, server) -> wyslijBloto(server, wartosc));
        PayloadTypeRegistry.playS2C().register(BlotoPayload.ID, BlotoPayload.CODEC);
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            Deszcz.tick(world);
            if (world.getDimension().hasSkyLight() && world.getGameRules().getValue(EROZJA) > 0) {
                Erozja.tick(world, Math.max(1, Math.min(128, world.getGameRules().getValue(PROMIEN))));
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (ServerPlayNetworking.canSend(handler.getPlayer(), BlotoPayload.ID)) {
                ServerPlayNetworking.send(handler.getPlayer(), new BlotoPayload(regula(server, BLOTO)));
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> Komendy.zarejestruj(dispatcher));
    }

    private static void wyslijBloto(MinecraftServer server, int tryb) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (ServerPlayNetworking.canSend(p, BlotoPayload.ID)) ServerPlayNetworking.send(p, new BlotoPayload(tryb));
        }
    }
}
