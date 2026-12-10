package pl.customstructures;

import io.papermc.paper.datapack.DatapackRegistrar;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Rejestruje datapack ze strukturami przez Lifecycle API, zanim serwer wczyta światy.
 * Dzięki temu struktury generują się w nowych chunkach każdego świata bez ręcznego wgrywania datapacka.
 *
 * <p>Kolejność źródeł datapacka:
 * <ol>
 *     <li>datapack wbudowany w jar (zasób {@code /custom_structures});</li>
 *     <li>folder {@code plugins/CustomStructures/custom_structures/};</li>
 *     <li>dowolny plik .zip w {@code plugins/CustomStructures/} zawierający
 *         {@code .../datapacks/custom_structures/pack.mcmeta} (np. mc_world_custom_structures.zip)
 *         – zostaje automatycznie wypakowany do punktu 2.</li>
 * </ol>
 */
public final class CustomStructuresBootstrap implements PluginBootstrap {

    /** Katalog datapacka w jarze i w folderze pluginu. */
    public static final String PACK_DIR = "custom_structures";
    /** Identyfikator paczki w menedżerze datapacków. */
    public static final String PACK_ID = "custom_structures";

    private boolean announced;

    @Override
    public void bootstrap(@NotNull BootstrapContext context) {
        context.getLifecycleManager().registerEventHandler(LifecycleEvents.DATAPACK_DISCOVERY.newHandler(event -> {
            Consumer<DatapackRegistrar.Configurer> configurer = c -> c
                    .title(Component.text("CustomStructures"))
                    .autoEnableOnServerStart(true);
            try {
                URL embedded = getClass().getResource("/" + PACK_DIR + "/pack.mcmeta");
                if (embedded != null) {
                    event.registrar().discoverPack(context.getPluginMeta(),
                            getClass().getResource("/" + PACK_DIR).toURI(), PACK_ID, configurer);
                    log(context, "Zarejestrowano datapack wbudowany w jar.");
                    return;
                }
                Path external = findExternalPack(context);
                if (external != null) {
                    event.registrar().discoverPack(context.getPluginMeta(), external, PACK_ID, configurer);
                    log(context, "Zarejestrowano datapack z folderu " + external + ".");
                    return;
                }
                context.getLogger().error("Brak datapacka! Wrzuć mc_world_custom_structures.zip (albo folder {}) do {} i zrestartuj serwer.",
                        PACK_DIR, context.getDataDirectory());
            } catch (Exception e) {
                context.getLogger().error("Nie udało się zarejestrować datapacka.", e);
            }
        }));
    }

    private void log(BootstrapContext context, String message) {
        if (!announced) {
            announced = true;
            context.getLogger().info(message);
        }
    }

    private static Path findExternalPack(BootstrapContext context) throws IOException {
        Path dataDir = context.getDataDirectory();
        Path packDir = dataDir.resolve(PACK_DIR);
        if (Files.isRegularFile(packDir.resolve("pack.mcmeta"))) {
            return packDir;
        }
        if (!Files.isDirectory(dataDir)) {
            return null;
        }
        try (DirectoryStream<Path> zips = Files.newDirectoryStream(dataDir, "*.zip")) {
            for (Path zip : zips) {
                if (extractPack(zip, packDir)) {
                    context.getLogger().info("Wypakowano datapack z {} do {}.", zip.getFileName(), packDir);
                    return packDir;
                }
            }
        }
        return null;
    }

    /** Wypakowuje folder datapacka custom_structures (tam, gdzie leży jego pack.mcmeta) z archiwum. */
    private static boolean extractPack(Path zipPath, Path target) throws IOException {
        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            String prefix = null;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName().replace('\\', '/');
                if (name.equals(PACK_DIR + "/pack.mcmeta") || name.endsWith("/" + PACK_DIR + "/pack.mcmeta")) {
                    String candidate = name.substring(0, name.length() - "pack.mcmeta".length());
                    if (prefix == null || candidate.length() < prefix.length()) {
                        prefix = candidate;
                    }
                }
            }
            if (prefix == null) {
                return false;
            }
            Path root = target.toAbsolutePath().normalize();
            entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName().replace('\\', '/');
                if (!name.startsWith(prefix) || name.length() == prefix.length()) continue;
                Path out = root.resolve(name.substring(prefix.length())).normalize();
                if (!out.startsWith(root)) continue; // ochrona przed ścieżkami typu ../
                if (entry.isDirectory()) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            return Files.isRegularFile(root.resolve("pack.mcmeta"));
        }
    }
}
