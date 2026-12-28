package kr.minigame;

import kr.minigame.games.AnvilDodgeGame;
import kr.minigame.games.BattleRoyaleGame;
import kr.minigame.games.SpleefGame;
import kr.minigame.games.TagGame;
import kr.minigame.games.TntRunGame;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** 아레나 저장소 + 진행 중인 게임/참가자 관리 */
public final class GameManager {

    private final MiniGamePlugin plugin;
    private final File file;
    private final Map<String, Arena> arenas = new LinkedHashMap<>();
    private final Map<String, Game> games = new HashMap<>();
    private final Map<UUID, Game> playerGame = new HashMap<>();
    private Location lobby;

    public GameManager(MiniGamePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arenas.yml");
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------
    // 저장 / 불러오기
    // ------------------------------------------------------------
    public void load() {
        arenas.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        String l = yml.getString("lobby");
        lobby = l == null ? null : Arena.stringToLoc(l);
        ConfigurationSection sec = yml.getConfigurationSection("arenas");
        if (sec == null) {
            return;
        }
        for (String name : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(name);
            if (s == null) {
                continue;
            }
            Arena a = Arena.load(name, s);
            if (a != null) {
                arenas.put(key(name), a);
            }
        }
    }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("lobby", lobby == null ? null : Arena.locToString(lobby));
        for (Arena a : arenas.values()) {
            a.save(yml.createSection("arenas." + a.name));
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("arenas.yml 저장 실패: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------
    // 아레나
    // ------------------------------------------------------------
    public Location lobby() { return lobby; }

    public void setLobby(Location l) {
        this.lobby = l;
        save();
    }

    public Arena arena(String name) { return arenas.get(key(name)); }

    public Collection<Arena> arenas() { return arenas.values(); }

    public Arena createArena(String name, GameType type) {
        Arena a = new Arena(name, type);
        arenas.put(key(name), a);
        save();
        return a;
    }

    public void deleteArena(String name) {
        Game g = games.get(key(name));
        if (g != null) {
            g.forceStop();
        }
        arenas.remove(key(name));
        save();
    }

    // ------------------------------------------------------------
    // 게임
    // ------------------------------------------------------------
    public Game gameOf(Player p) { return playerGame.get(p.getUniqueId()); }

    public Game gameOfEntity(Entity e) {
        for (Game g : games.values()) {
            if (g.ownsEntity(e)) {
                return g;
            }
        }
        return null;
    }

    public Game gameOfArena(Arena a) { return games.get(key(a.name)); }

    private Game create(Arena a) {
        return switch (a.type) {
            case ANVIL -> new AnvilDodgeGame(plugin, a);
            case SPLEEF -> new SpleefGame(plugin, a);
            case TNT_RUN -> new TntRunGame(plugin, a);
            case TAG -> new TagGame(plugin, a);
            case BATTLE_ROYALE -> new BattleRoyaleGame(plugin, a);
        };
    }

    /** 성공하면 null, 실패하면 이유 */
    public String join(Player p, Arena a) {
        if (playerGame.containsKey(p.getUniqueId())) {
            return "이미 다른 미니게임에 참가 중입니다. /미니게임 나가기";
        }
        if (!a.isReady()) {
            return "아직 설정이 끝나지 않은 아레나입니다. (필요: " + String.join(", ", a.problems()) + ")";
        }
        if (plugin.getConfig().getBoolean("require-arena-world", true) && !p.getWorld().equals(a.world())) {
            return "미니게임 월드에서만 참가할 수 있습니다. 먼저 /미니게임 으로 로비에 이동하세요.";
        }
        Game g = games.get(key(a.name));
        if (g == null || g.state() == Game.State.ENDED) {
            g = create(a);
            games.put(key(a.name), g);
        }
        String err = g.join(p);
        if (err == null) {
            playerGame.put(p.getUniqueId(), g);
        }
        return err;
    }

    public void leave(Player p) {
        Game g = playerGame.get(p.getUniqueId());
        if (g != null) {
            g.leave(p);
        }
    }

    public void unbind(UUID id) {
        playerGame.remove(id);
    }

    /** 게임이 완전히 끝났을 때 호출 */
    public void release(Game g) {
        games.remove(key(g.arena().name), g);
        playerGame.values().removeIf(v -> v == g);
    }

    // ------------------------------------------------------------
    // 게임 준비 (/미니게임 생성 선택 창에서 종류를 고르면 호출)
    // ------------------------------------------------------------
    /** 해당 종류의 아레나 중 needed 명이 들어갈 수 있는 곳을 찾는다. 이미 모이는 중인 게임을 우선한다. */
    private Arena findArena(GameType type, int needed) {
        Arena empty = null;
        Arena joinable = null;
        int joinableCount = -1;
        for (Arena a : arenas.values()) {
            if (a.type != type || !a.isReady() || a.maxPlayers < needed) {
                continue;
            }
            Game g = games.get(key(a.name));
            if (g == null || g.state() == Game.State.ENDED) {
                if (empty == null) {
                    empty = a;
                }
            } else if ((g.state() == Game.State.WAITING || g.state() == Game.State.COUNTDOWN)
                    && g.playerCount() + needed <= a.maxPlayers && g.playerCount() > joinableCount) {
                joinable = a;
                joinableCount = g.playerCount();
            }
        }
        return joinable != null ? joinable : empty;
    }

    /** 성공하면 null, 실패하면 이유 */
    public String prepare(Player host, GameType type) {
        if (playerGame.containsKey(host.getUniqueId())) {
            return "이미 다른 미니게임에 참가 중입니다. /미니게임 나가기";
        }
        Party party = plugin.parties().partyOf(host);
        if (party != null && !party.isLeader(host)) {
            return "파티에서는 방장만 미니게임을 고를 수 있습니다.";
        }
        boolean autoJoin = plugin.getConfig().getBoolean("party.auto-join-members", true);
        List<Player> members = new ArrayList<>();
        if (party != null) {
            for (UUID id : party.members()) {
                Player m = Bukkit.getPlayer(id);
                if (m != null && !m.equals(host) && !playerGame.containsKey(id)) {
                    members.add(m);
                }
            }
        }
        int needed = 1 + (autoJoin ? members.size() : 0);
        Arena arena = findArena(type, needed);
        if (arena == null) {
            return "지금 사용할 수 있는 " + type.display + " 아레나가 없습니다. (모두 사용 중이거나 인원이 부족합니다)";
        }
        String err = join(host, arena);
        if (err != null) {
            return err;
        }
        for (Player m : members) {
            boolean sameWorld = m.getWorld().equals(arena.world());
            if (autoJoin && !sameWorld) {
                m.sendMessage(MiniGamePlugin.msg(host.getName() + "님이 " + type.display + "을(를) 준비했습니다! 미니게임 월드로 이동한 뒤 참가하세요. ", NamedTextColor.YELLOW)
                        .append(Component.text("[로비로 이동]", NamedTextColor.GREEN)
                                .clickEvent(ClickEvent.runCommand("/미니게임"))
                                .hoverEvent(HoverEvent.showText(Component.text("/미니게임")))));
            } else if (autoJoin) {
                String e2 = join(m, arena);
                if (e2 != null) {
                    m.sendMessage(MiniGamePlugin.msg(e2, NamedTextColor.RED));
                } else {
                    m.sendMessage(MiniGamePlugin.msg("파티 방장 " + host.getName() + "님이 " + type.display + "을(를) 준비해 함께 참가했습니다.", NamedTextColor.GREEN));
                }
            } else {
                m.sendMessage(inviteMessage(host.getName() + "님이 " + type.display + "을(를) 준비했습니다! ", arena));
            }
        }
        if (plugin.getConfig().getBoolean("announce-ready", true)) {
            Game g = games.get(key(arena.name));
            int cnt = g == null ? 1 : g.playerCount();
            Component msg = inviteMessage(host.getName() + "님이 " + type.display + "을(를) 준비했습니다! ("
                    + cnt + "/" + arena.maxPlayers + ") ", arena);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!playerGame.containsKey(online.getUniqueId()) && !members.contains(online)
                        && online.getWorld().equals(arena.world())) {
                    online.sendMessage(msg);
                }
            }
        }
        return null;
    }

    private Component inviteMessage(String text, Arena arena) {
        return MiniGamePlugin.msg(text, NamedTextColor.YELLOW)
                .append(Component.text("[클릭하여 참가]", NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand("/미니게임 참가 " + arena.name))
                        .hoverEvent(HoverEvent.showText(Component.text("/미니게임 참가 " + arena.name))));
    }

    public void shutdown() {
        for (Game g : new ArrayList<>(games.values())) {
            g.forceStop();
        }
        games.clear();
        playerGame.clear();
    }
}
