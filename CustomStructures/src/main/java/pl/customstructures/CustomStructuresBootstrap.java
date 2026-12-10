package pl.customstructures;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.net.URL;

/**
 * Rejestruje datapack wbudowany w jar pluginu (zasób /custom_structures),
 * zanim serwer wczyta światy. Dzięki temu struktury z datapacka generują się
 * w nowych chunkach każdego świata bez ręcznego wgrywania datapacka.
 */
public final class CustomStructuresBootstrap implements PluginBootstrap {

    /** Katalog datapacka w jarze. */
    public static final String PACK_RESOURCE = "/custom_structures";
    /** Identyfikator paczki w menedżerze datapacków. */
    public static final String PACK_ID = "custom_structures";

    private boolean announced;

    @Override
    public void bootstrap(@NotNull BootstrapContext context) {
        context.getLifecycleManager().registerEventHandler(LifecycleEvents.DATAPACK_DISCOVERY.newHandler(event -> {
            URL url = getClass().getResource(PACK_RESOURCE + "/pack.mcmeta");
            if (url == null) {
                context.getLogger().error("Brak datapacka w jarze ({}). Struktury NIE zostaną zarejestrowane.", PACK_RESOURCE);
                return;
            }
            try {
                URI packUri = getClass().getResource(PACK_RESOURCE).toURI();
                event.registrar().discoverPack(context.getPluginMeta(), packUri, PACK_ID, configurer -> configurer
                        .title(Component.text("CustomStructures"))
                        .autoEnableOnServerStart(true));
                if (!announced) {
                    announced = true;
                    context.getLogger().info("Zarejestrowano wbudowany datapack '{}'.", PACK_ID);
                }
            } catch (Exception e) {
                context.getLogger().error("Nie udało się zarejestrować wbudowanego datapacka.", e);
            }
        }));
    }
}
