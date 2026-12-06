package pl.tboty.bot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import pl.tboty.Paths;

/**
 * Paczki zasobów serwera - port pl.easybot.bot.Packs.
 * Pobiera paczkę (z nagłówkami jak klient MC, weryfikacja SHA-1) i zgłasza statusy
 * ACCEPTED -> DOWNLOADED -> LOADED z "ludzkimi" opóźnieniami. Pobrane paczki są
 * współdzielone przez boty (ten sam hash = jeden plik), a z paczki brane są tłumaczenia.
 */
final class Packs {
    static final int LOADED = 0;
    static final int DECLINED = 1;
    static final int FAILED_DOWNLOAD = 2;
    static final int ACCEPTED = 3;
    static final int DOWNLOADED = 4;
    static final int INVALID_URL = 5;
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20)).build();
    private static final Map<String, Object> LOCKS = new ConcurrentHashMap<>();
    private static final Map<Path, Map<String, String>> LANG_CACHE = Collections.synchronizedMap(new HashMap<>());
    private final String name;
    private final UUID uuid;
    private final BiConsumer<UUID, Integer> status;
    private final Map<UUID, Path> applied = new LinkedHashMap<>();
    private java.util.concurrent.CompletableFuture<Void> chain = java.util.concurrent.CompletableFuture.completedFuture(null);
    private volatile Map<String, String> language = Map.of();
    private volatile boolean shutdown;

    Packs(String name, UUID uuid, BiConsumer<UUID, Integer> status) {
        this.name = name;
        this.uuid = uuid;
        this.status = status;
    }

    void shutdown() {
        this.shutdown = true;
    }

    void push(UUID id, String url, String hash) {
        URL parsed = parse(url);
        if (parsed == null) {
            this.status.accept(id, INVALID_URL);
            return;
        }
        // operacje blokujące - na puli IO, ale po kolei dla tego bota
        this.then(() -> {
            try {
                this.run(id, parsed, hash);
            } catch (InterruptedException ignored) {
            }
        });
    }

    private synchronized void then(Runnable r) {
        this.chain = this.chain.thenRunAsync(() -> {
            if (!this.shutdown) {
                r.run();
            }
        }, Worker.IO).exceptionally(t -> null);
    }

    private void run(UUID id, URL parsed, String hash) throws InterruptedException {
        if (this.shutdown) {
            return;
        }
        // w grze bez zgody na paczki pojawia się okno z pytaniem - bot "klika" po chwili
        Thread.sleep(ThreadLocalRandom.current().nextLong(1400L, 3200L));
        this.status.accept(id, ACCEPTED);
        Path file = this.download(parsed, hash);
        if (file == null) {
            this.status.accept(id, FAILED_DOWNLOAD);
            return;
        }
        this.status.accept(id, DOWNLOADED);
        long start = System.currentTimeMillis();
        synchronized (this.applied) {
            this.applied.put(id, file);
        }
        this.language = this.build();
        long rest = ThreadLocalRandom.current().nextLong(900L, 2200L) - (System.currentTimeMillis() - start);
        if (rest > 0L) {
            Thread.sleep(rest);
        }
        this.status.accept(id, LOADED);
    }

    void pop(UUID id) {
        this.then(() -> {
            synchronized (this.applied) {
                if (id == null) {
                    this.applied.clear();
                } else {
                    this.applied.remove(id);
                }
            }
            this.language = this.build();
        });
    }

    Map<String, String> language() {
        return this.language;
    }

    private Path download(URL url, String hash) {
        String expected = hash != null && hash.matches("[0-9a-fA-F]{40}") ? hash.toLowerCase() : null;
        try {
            Path dir = Paths.data().resolve("downloads");
            Files.createDirectories(dir);
            String fileName = expected != null ? expected : sha1Hex(url.toString().getBytes(StandardCharsets.UTF_8)) + "-nohash";
            Path target = dir.resolve(fileName + ".zip");
            Object lock = LOCKS.computeIfAbsent(fileName, k -> new Object());
            synchronized (lock) {
                if (expected != null && Files.exists(target) && expected.equals(sha1Hex(Files.readAllBytes(target)))) {
                    return target;
                }
                String v = "1.21.4";
                HttpRequest req = HttpRequest.newBuilder(url.toURI())
                        .timeout(Duration.ofMinutes(5))
                        .header("X-Minecraft-Username", this.name)
                        .header("X-Minecraft-UUID", this.uuid.toString().replace("-", ""))
                        .header("X-Minecraft-Version", v)
                        .header("X-Minecraft-Version-ID", v)
                        .header("X-Minecraft-Pack-Format", "46")
                        .header("User-Agent", "Minecraft Java/" + v)
                        .GET().build();
                Path tmp = dir.resolve(fileName + "." + Thread.currentThread().getId() + ".part");
                HttpResponse<Path> res = HTTP.send(req, HttpResponse.BodyHandlers.ofFile(tmp));
                if (res.statusCode() / 100 != 2) {
                    Files.deleteIfExists(tmp);
                    return null;
                }
                if (Files.size(tmp) > 262144000L) {
                    Files.deleteIfExists(tmp);
                    return null;
                }
                if (expected != null && !expected.equals(sha1Hex(Files.readAllBytes(tmp)))) {
                    Files.deleteIfExists(tmp);
                    return null;
                }
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                LANG_CACHE.remove(target);
                return target;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, String> build() {
        List<Path> files;
        synchronized (this.applied) {
            files = new ArrayList<>(this.applied.values());
        }
        if (files.isEmpty()) {
            return Map.of();
        }
        Map<String, String> m = new HashMap<>();
        for (Path p : files) {
            m.putAll(LANG_CACHE.computeIfAbsent(p, Packs::langOf));
        }
        return m;
    }

    private static Map<String, String> langOf(Path zip) {
        Map<String, String> m = new HashMap<>();
        try (ZipFile z = new ZipFile(zip.toFile())) {
            for (String code : new String[]{"en_us", Text.language}) {
                var entries = z.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    String n = e.getName().toLowerCase();
                    if (n.startsWith("assets/") && n.endsWith("/lang/" + code + ".json")) {
                        try (InputStream in = z.getInputStream(e)) {
                            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                            o.entrySet().forEach(en -> {
                                if (en.getValue().isJsonPrimitive()) {
                                    m.put(en.getKey(), en.getValue().getAsString());
                                }
                            });
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return m;
    }

    private static String sha1Hex(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
    }

    private static URL parse(String url) {
        try {
            URL u = new URI(url).toURL();
            return !"http".equals(u.getProtocol()) && !"https".equals(u.getProtocol()) ? null : u;
        } catch (Exception e) {
            return null;
        }
    }
}
