package kr.minigame;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 모든 미니게임의 공통 뼈대.
 * 상태: WAITING -> COUNTDOWN -> PLAYING -> ENDED
 * 각 게임은 onStart / onSecond / onEnd 와 이벤트 훅만 구현하면 된다.
 */
public abstract class Game {

    public enum State { WAITING, COUNTDOWN, PLAYING, ENDED }

    protected final MiniGamePlugin plugin;
    protected final Arena arena;
    protected final Random random = new Random();

    protected State state = State.WAITING;
    /** 참가자(대기 포함) 와 입장 전 상태 */
    protected final Map<UUID, PlayerState> saved = new LinkedHashMap<>();
    /** 아직 살아서 경기 중인 플레이어 */
    protected final Set<UUID> alive = new LinkedHashSet<>();
    /** 이 게임이 만든 엔티티(모루 등) */
    protected final Set<UUID> entities = new HashSet<>();
    protected int elapsed = 0;

    private final List<BukkitTask> tasks = new ArrayList<>();
    private BukkitTask countdownTask;
    private int countdownLeft;
    private ArenaSnapshot snapshot;
    private boolean cleaned = false;

    protected Game(MiniGamePlugin plugin, Arena arena) {
        this.plugin = plugin;
        this.arena = arena;
    }

    // ------------------------------------------------------------
    // 게임별로 구현/재정의하는 부분
    // ------------------------------------------------------------
    protected abstract void onStart();

    protected void onSecond() { }

    protected void onEnd() { }

    protected void onCleanup() { }

    protected void onEliminated(Player p) { }

    /** 진행 중 참가자가 나갔을 때 */
    protected void onPlayerRemoved(Player p, boolean wasAlive) { }

    protected boolean usesSnapshot() { return false; }

    protected int timeLimitSeconds() { return 0; }

    protected GameMode gameMode() { return GameMode.ADVENTURE; }

    protected String statusLine(Player p) {
        return "생존 " + alive.size() + "명 | 경과 " + fmtTime(elapsed);
    }

    public boolean canBreak(Player p, Block b) { return false; }

    public boolean canPlace(Player p, Block b) { return false; }

    public boolean allowItemDrop() { return false; }

    public boolean allowPickup() { return false; }

    public boolean allowHunger() { return false; }

    public boolean allowInventory() { return false; }

    /** 기본: 모든 피해 무효. 필요한 게임에서 재정의 */
    public void onDamage(Player victim, EntityDamageEvent e) {
        e.setCancelled(true);
    }

    /** 치명 피해를 입었을 때 (죽는 대신 호출됨) */
    public void onLethal(Player p, EntityDamageEvent e) {
        eliminate(p, p.getName() + "님이 탈락했습니다.");
    }

    public void onToggleFlight(Player p, PlayerToggleFlightEvent e) { }

    public void onProjectileHit(ProjectileHitEvent e) { }

    public void onEntityChangeBlock(EntityChangeBlockEvent e) { }

    protected void onTimeUp() {
        end(new ArrayList<>(alive));
    }

    protected Location spawnFor(int index) {
        return arena.spawns.get(index % arena.spawns.size());
    }

    protected void checkWin() {
        if (state == State.PLAYING && alive.size() <= 1) {
            end(new ArrayList<>(alive));
        }
    }

    // ------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------
    public Arena arena() { return arena; }

    public State state() { return state; }

    public int playerCount() { return saved.size(); }

    public boolean isParticipant(Player p) { return saved.containsKey(p.getUniqueId()); }

    public boolean isAlive(Player p) { return alive.contains(p.getUniqueId()); }

    public boolean ownsEntity(Entity e) { return entities.contains(e.getUniqueId()); }

    protected List<Player> players() {
        List<Player> list = new ArrayList<>();
        for (UUID id : saved.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }

    protected List<Player> alivePlayers() {
        List<Player> list = new ArrayList<>();
        for (UUID id : alive) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }

    protected void broadcast(String text, NamedTextColor color) {
        Component c = MiniGamePlugin.msg(text, color);
        for (Player p : players()) {
            p.sendMessage(c);
        }
    }

    protected void sound(Sound s, float pitch) {
        for (Player p : players()) {
            p.playSound(p.getLocation(), s, 1.0f, pitch);
        }
    }

    protected static String fmtTime(int seconds) {
        return String.format("%d:%02d", Math.max(0, seconds) / 60, Math.max(0, seconds) % 60);
    }

    protected static Player attackerOf(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    protected Set<Material> materials(String path, List<String> def) {
        List<String> names = plugin.getConfig().isList(path) ? plugin.getConfig().getStringList(path) : def;
        Set<Material> set = new HashSet<>();
        for (String n : names) {
            Material m = Material.matchMaterial(n);
            if (m != null) {
                set.add(m);
            }
        }
        return set;
    }

    // ------------------------------------------------------------
    // 태스크 도우미 (게임이 끝나면 자동 취소)
    // ------------------------------------------------------------
    protected BukkitTask repeat(long periodTicks, Runnable r) {
        BukkitTask t = Bukkit.getScheduler().runTaskTimer(plugin, r, periodTicks, periodTicks);
        tasks.add(t);
        return t;
    }

    private void cancelTasks() {
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        tasks.clear();
    }

    // ------------------------------------------------------------
    // 참가 / 퇴장
    // ------------------------------------------------------------
    /** 성공하면 null, 실패하면 이유 문장 */
    public String join(Player p) {
        if (state == State.PLAYING || state == State.ENDED) {
            return "이미 진행 중인 게임입니다.";
        }
        if (saved.size() >= arena.maxPlayers) {
            return "인원이 가득 찼습니다.";
        }
        saved.put(p.getUniqueId(), PlayerState.capture(p));
        PlayerState.prepare(p, GameMode.ADVENTURE);
        p.teleport(arena.waitingLocation());
        broadcast(p.getName() + "님이 참가했습니다. (" + saved.size() + "/" + arena.maxPlayers + ")", NamedTextColor.YELLOW);
        if (state == State.WAITING && saved.size() >= arena.minPlayers) {
            startCountdown();
        } else if (state == State.COUNTDOWN && saved.size() >= arena.maxPlayers && countdownLeft > 5) {
            countdownLeft = 5;
        }
        return null;
    }

    public void leave(Player p) {
        PlayerState st = saved.remove(p.getUniqueId());
        if (st == null) {
            return;
        }
        boolean wasAlive = alive.remove(p.getUniqueId());
        plugin.manager().unbind(p.getUniqueId());
        st.restore(p, plugin.manager().lobby());
        broadcast(p.getName() + "님이 나갔습니다.", NamedTextColor.GRAY);
        if (state == State.PLAYING) {
            onPlayerRemoved(p, wasAlive);
            checkWin();
        } else if (state == State.COUNTDOWN && saved.size() < arena.minPlayers) {
            cancelCountdown();
            state = State.WAITING;
            broadcast("인원이 부족해 카운트다운이 취소되었습니다.", NamedTextColor.RED);
        }
    }

    // ------------------------------------------------------------
    // 시작 / 종료
    // ------------------------------------------------------------
    private void startCountdown() {
        state = State.COUNTDOWN;
        countdownLeft = plugin.getConfig().getInt("countdown-seconds", 20);
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (countdownLeft <= 0) {
                cancelCountdown();
                start(false);
                return;
            }
            if (countdownLeft <= 5 || countdownLeft % 10 == 0) {
                broadcast(countdownLeft + "초 후 " + arena.type.display + "이(가) 시작됩니다!", NamedTextColor.AQUA);
                sound(Sound.UI_BUTTON_CLICK, 1.0f);
            }
            countdownLeft--;
        }, 0L, 20L);
    }

    private void cancelCountdown() {
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
    }

    /** 관리자 강제 시작 (인원이 부족해도 시작) */
    public void forceStart() {
        if (state == State.WAITING || state == State.COUNTDOWN) {
            cancelCountdown();
            start(true);
        }
    }

    private void start(boolean force) {
        if (saved.isEmpty() || (!force && saved.size() < arena.minPlayers)) {
            state = State.WAITING;
            return;
        }
        state = State.PLAYING;
        elapsed = 0;
        if (usesSnapshot()) {
            snapshot = ArenaSnapshot.capture(arena, plugin.getConfig().getLong("max-snapshot-blocks", 4000000L));
            if (snapshot == null) {
                broadcast("아레나가 너무 커서 게임 후 맵 복구가 되지 않습니다! (max-snapshot-blocks)", NamedTextColor.RED);
            }
        }
        alive.addAll(saved.keySet());
        List<Player> list = players();
        java.util.Collections.shuffle(list, random);
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i);
            PlayerState.prepare(p, gameMode());
            p.teleport(spawnFor(i));
            p.showTitle(Title.title(Component.text(arena.type.display, NamedTextColor.GOLD),
                    Component.text("게임 시작!", NamedTextColor.YELLOW)));
        }
        sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f);
        onStart();
        repeat(20L, this::secondTick);
    }

    private void secondTick() {
        if (state != State.PLAYING) {
            return;
        }
        elapsed++;
        onSecond();
        if (state != State.PLAYING) {
            return;
        }
        int limit = timeLimitSeconds();
        if (limit > 0 && elapsed >= limit) {
            onTimeUp();
            return;
        }
        for (Player p : players()) {
            p.sendActionBar(Component.text(statusLine(p), NamedTextColor.WHITE));
        }
    }

    public void eliminate(Player p, String reason) {
        if (state != State.PLAYING || !alive.remove(p.getUniqueId())) {
            return;
        }
        p.setGameMode(GameMode.SPECTATOR);
        p.setFallDistance(0f);
        p.setVelocity(new org.bukkit.util.Vector());
        if (p.getLocation().getY() < arena.minY() || !arena.contains(p.getLocation())) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) {
                    p.teleport(arena.spectatorSpot());
                }
            });
        }
        p.showTitle(Title.title(Component.text("탈락!", NamedTextColor.RED),
                Component.text("관전 모드로 전환됩니다", NamedTextColor.GRAY)));
        broadcast(reason + " (남은 인원 " + alive.size() + "명)", NamedTextColor.RED);
        onEliminated(p);
        checkWin();
    }

    protected void end(Collection<UUID> winnerIds) {
        if (state == State.ENDED) {
            return;
        }
        cancelCountdown();
        state = State.ENDED;
        cancelTasks();
        onEnd();

        List<String> names = new ArrayList<>();
        for (UUID id : winnerIds) {
            String n = Bukkit.getOfflinePlayer(id).getName();
            if (n != null) {
                names.add(n);
            }
        }
        Component main;
        Component sub;
        if (names.isEmpty()) {
            main = Component.text("무승부", NamedTextColor.GRAY);
            sub = Component.text("승자가 없습니다", NamedTextColor.GRAY);
        } else {
            main = Component.text("승리!", NamedTextColor.GOLD);
            sub = Component.text(String.join(", ", names), NamedTextColor.YELLOW);
        }
        for (Player p : players()) {
            p.showTitle(Title.title(main, sub));
        }
        sound(Sound.ENTITY_PLAYER_LEVELUP, 1.0f);
        broadcast(names.isEmpty() ? "게임이 무승부로 끝났습니다." : "우승: " + String.join(", ", names), NamedTextColor.GOLD);

        long delay = plugin.getConfig().getInt("end-delay-seconds", 6) * 20L;
        Bukkit.getScheduler().runTaskLater(plugin, this::finish, delay);
    }

    /** 즉시 중단하고 모두 원래대로 복구 (관리자 강제 종료/서버 종료) */
    public void forceStop() {
        cancelCountdown();
        cancelTasks();
        if (state == State.PLAYING) {
            onEnd();
        }
        state = State.ENDED;
        finish();
    }

    private void finish() {
        if (cleaned) {
            return;
        }
        cleaned = true;
        cancelCountdown();
        cancelTasks();
        for (UUID id : new ArrayList<>(entities)) {
            Entity e = Bukkit.getEntity(id);
            if (e != null) {
                e.remove();
            }
        }
        entities.clear();
        onCleanup();
        if (snapshot != null) {
            snapshot.restore();
        }
        for (Map.Entry<UUID, PlayerState> en : saved.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) {
                en.getValue().restore(p, plugin.manager().lobby());
            }
        }
        saved.clear();
        alive.clear();
        plugin.manager().release(this);
    }
}
