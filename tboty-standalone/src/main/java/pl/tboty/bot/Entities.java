package pl.tboty.bot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Byty wokół bota (tylko żywe, do popychania) - port pl.easybot.bot.Entities. */
final class Entities {
    private final Map<Integer, Mob> mobs = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final Map<UUID, Boolean> spectators = new HashMap<>();
    private final Map<String, String> members = new HashMap<>();
    private final Map<String, String> rules = new HashMap<>();

    void clearWorld() {
        this.mobs.clear();
    }

    void clearAll() {
        this.mobs.clear();
        this.names.clear();
        this.spectators.clear();
        this.members.clear();
        this.rules.clear();
    }

    void spawn(int id, UUID uuid, int type, double x, double y, double z) {
        boolean keep = type >= 0 && type < McData.entityLiving.length && type != McData.armorStandType
                && (type == McData.playerType || McData.entityLiving[type]);
        if (keep) {
            this.mobs.put(id, new Mob(uuid, type, x, y, z));
        } else {
            this.mobs.remove(id);
        }
    }

    void moveBy(int id, double dx, double dy, double dz) {
        Mob m = this.mobs.get(id);
        if (m != null) {
            m.x += dx;
            m.y += dy;
            m.z += dz;
        }
    }

    void moveTo(int id, double x, double y, double z) {
        Mob m = this.mobs.get(id);
        if (m != null) {
            m.x = x;
            m.y = y;
            m.z = z;
        }
    }

    Mob get(int id) {
        return this.mobs.get(id);
    }

    void remove(int id) {
        this.mobs.remove(id);
    }

    void playerName(UUID id, String name) {
        this.names.put(id, name);
    }

    void playerMode(UUID id, boolean spectator) {
        this.spectators.put(id, spectator);
    }

    void playerRemove(Iterable<UUID> ids) {
        for (UUID id : ids) {
            this.names.remove(id);
            this.spectators.remove(id);
        }
    }

    void teamRemove(String team) {
        this.rules.remove(team);
        this.members.values().removeIf(team::equals);
    }

    void teamRule(String team, String rule) {
        this.rules.put(team, rule);
    }

    void teamAdd(String team, String[] players) {
        for (String name : players) {
            this.members.put(name, team);
        }
    }

    void teamRemovePlayers(String team, String[] players) {
        for (String name : players) {
            this.members.remove(name, team);
        }
    }

    private String teamOf(Mob m) {
        String key = m.type == McData.playerType ? this.names.get(m.uuid) : m.uuid.toString();
        return key == null ? null : this.members.get(key);
    }

    private String rule(String team) {
        return team == null ? "always" : this.rules.getOrDefault(team, "always");
    }

    void pushes(Body body, String self, boolean spectator) {
        if (!spectator && !body.flying) {
            Box me = body.box();
            String myTeam = this.members.get(self);
            String myRule = this.rule(myTeam);
            if (!myRule.equals("never")) {
                for (Mob m : this.mobs.values()) {
                    // najpierw tani test pudełek (bez alokacji), potem reszta - przy setkach graczy na spawnie to O(n^2)
                    float hw = McData.entityWidth[m.type] / 2.0F;
                    if (m.x + hw <= me.minX || m.x - hw >= me.maxX || m.z + hw <= me.minZ || m.z - hw >= me.maxZ
                            || m.y >= me.maxY || m.y + McData.entityHeight[m.type] <= me.minY) {
                        continue;
                    }
                    if (m.type != McData.playerType || !this.spectators.getOrDefault(m.uuid, false)) {
                        String team = this.teamOf(m);
                        String rule = this.rule(team);
                        if (!rule.equals("never")) {
                            boolean same = team != null && team.equals(myTeam);
                            if ((!rule.equals("pushOwnTeam") && !myRule.equals("pushOwnTeam") || !same)
                                    && (!rule.equals("pushOtherTeams") && !myRule.equals("pushOtherTeams") || same)) {
                                body.push(m.x, m.z);
                            }
                        }
                    }
                }
            }
        }
    }

    static final class Mob {
        final UUID uuid;
        final int type;
        double x;
        double y;
        double z;

        Mob(UUID uuid, int type, double x, double y, double z) {
            this.uuid = uuid;
            this.type = type;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        Box box() {
            float w = McData.entityWidth[this.type] / 2.0F;
            float h = McData.entityHeight[this.type];
            return new Box(this.x - w, this.y, this.z - w, this.x + w, this.y + h, this.z + w);
        }
    }
}
