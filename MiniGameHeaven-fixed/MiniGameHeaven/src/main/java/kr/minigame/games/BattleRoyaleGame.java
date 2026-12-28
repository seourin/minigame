package kr.minigame.games;

import kr.minigame.Arena;
import kr.minigame.Game;
import kr.minigame.MiniGamePlugin;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Barrel;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 배틀로얄: 아레나 안의 상자(Chest/Barrel)에 시작 시 전리품이 채워지고,
 * 자기장이 단계적으로 줄어든다. 시작 후 일정 시간은 PvP 금지(보호 시간).
 * 죽으면 아이템을 떨어뜨리고 관전, 마지막 생존자가 승리.
 */
public final class BattleRoyaleGame extends Game {

    private record Phase(int waitSec, int shrink, double ratio) { }

    private record Loot(Material material, int min, int max, int weight) { }

    private final List<Phase> phases = new ArrayList<>();
    private final List<Loot> loot = new ArrayList<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, UUID> lastAttacker = new HashMap<>();

    private WorldBorder border;
    private double centerX;
    private double centerZ;
    private double fromSize;
    private double toSize;
    private double curSize;
    private double initialSize;
    private int phase;
    private int phaseElapsed;
    private int grace;

    public BattleRoyaleGame(MiniGamePlugin plugin, Arena arena) {
        super(plugin, arena);
    }

    @Override
    public boolean allowItemDrop() { return true; }

    @Override
    public boolean allowPickup() { return true; }

    @Override
    public boolean allowHunger() { return true; }

    @Override
    public boolean allowInventory() { return true; }

    @Override
    protected int timeLimitSeconds() {
        return plugin.getConfig().getInt("battle-royale.max-seconds", 1500);
    }

    // ------------------------------------------------------------
    // 시작
    // ------------------------------------------------------------
    private static double num(Map<?, ?> m, String key, double def) {
        Object o = m.get(key);
        return o instanceof Number n ? n.doubleValue() : def;
    }

    private void loadConfig() {
        phases.clear();
        for (Map<?, ?> m : plugin.getConfig().getMapList("battle-royale.phases")) {
            phases.add(new Phase((int) num(m, "wait", 60), (int) num(m, "shrink", 45), num(m, "size", 0.5)));
        }
        if (phases.isEmpty()) {
            phases.add(new Phase(90, 60, 0.55));
            phases.add(new Phase(60, 45, 0.30));
            phases.add(new Phase(45, 30, 0.12));
            phases.add(new Phase(30, 30, 0.03));
        }
        loot.clear();
        for (String line : plugin.getConfig().getStringList("battle-royale.loot")) {
            String[] t = line.trim().split("\\s+");
            if (t.length < 4) {
                continue;
            }
            Material m = Material.matchMaterial(t[0]);
            if (m == null) {
                continue;
            }
            try {
                loot.add(new Loot(m, Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3])));
            } catch (NumberFormatException ignored) {
                // 잘못된 줄은 건너뜀
            }
        }
    }

    @Override
    protected Location spawnFor(int index) {
        if (index < arena.spawns.size()) {
            return arena.spawns.get(index);
        }
        // 스폰이 부족하면 아레나 안의 랜덤 지표면
        World w = arena.world();
        int x = arena.minX() + 5 + random.nextInt(Math.max(1, arena.sizeX() - 10));
        int z = arena.minZ() + 5 + random.nextInt(Math.max(1, arena.sizeZ() - 10));
        return new Location(w, x + 0.5, w.getHighestBlockYAt(x, z) + 1.0, z + 0.5);
    }

    @Override
    protected void onStart() {
        loadConfig();
        kills.clear();
        lastAttacker.clear();
        grace = plugin.getConfig().getInt("battle-royale.grace-period-seconds", 30);

        centerX = (arena.minX() + arena.maxX() + 1) / 2.0;
        centerZ = (arena.minZ() + arena.maxZ() + 1) / 2.0;
        initialSize = Math.max(arena.sizeX(), arena.sizeZ());
        curSize = initialSize;
        fromSize = initialSize;
        toSize = initialSize * phases.get(0).ratio();
        phase = 0;
        phaseElapsed = 0;

        border = Bukkit.createWorldBorder();
        border.setCenter(centerX, centerZ);
        border.setSize(initialSize);
        border.setWarningDistance(10);
        for (Player p : players()) {
            p.setWorldBorder(border);
        }

        forEachInventory(this::fillChest);
        broadcast("상자에서 장비를 찾으세요! " + grace + "초 동안 PvP가 금지됩니다.", NamedTextColor.AQUA);
    }

    // ------------------------------------------------------------
    // 전리품
    // ------------------------------------------------------------
    private void forEachInventory(Consumer<Inventory> action) {
        World w = arena.world();
        if (w == null) {
            return;
        }
        for (int chunkX = arena.minX() >> 4; chunkX <= arena.maxX() >> 4; chunkX++) {
            for (int chunkZ = arena.minZ() >> 4; chunkZ <= arena.maxZ() >> 4; chunkZ++) {
                for (BlockState st : w.getChunkAt(chunkX, chunkZ).getTileEntities()) {
                    if (!(st instanceof Chest) && !(st instanceof Barrel)) {
                        continue;
                    }
                    if (!arena.contains(st.getLocation())) {
                        continue;
                    }
                    Inventory inv = st instanceof Chest c ? c.getBlockInventory() : ((Barrel) st).getInventory();
                    action.accept(inv);
                }
            }
        }
    }

    private void fillChest(Inventory inv) {
        inv.clear();
        if (loot.isEmpty()) {
            return;
        }
        int min = plugin.getConfig().getInt("battle-royale.chest-items-min", 3);
        int max = Math.max(min, plugin.getConfig().getInt("battle-royale.chest-items-max", 6));
        int n = min + random.nextInt(max - min + 1);
        int total = 0;
        for (Loot l : loot) {
            total += Math.max(1, l.weight());
        }
        for (int i = 0; i < n; i++) {
            int r = random.nextInt(total);
            for (Loot l : loot) {
                r -= Math.max(1, l.weight());
                if (r < 0) {
                    int amount = l.min() + random.nextInt(Math.max(1, l.max() - l.min() + 1));
                    inv.setItem(random.nextInt(inv.getSize()), new ItemStack(l.material(), amount));
                    break;
                }
            }
        }
    }

    // ------------------------------------------------------------
    // 진행: 자기장
    // ------------------------------------------------------------
    @Override
    protected void onSecond() {
        zoneTick();
        double half = curSize / 2.0;
        double dmg = plugin.getConfig().getDouble("battle-royale.zone-damage", 1.0) * (1 + phase);
        for (Player p : alivePlayers()) {
            Location l = p.getLocation();
            if (Math.abs(l.getX() - centerX) > half || Math.abs(l.getZ() - centerZ) > half) {
                p.damage(dmg);
            }
        }
        if (elapsed == grace && grace > 0) {
            broadcast("보호 시간이 끝났습니다! 이제 PvP가 가능합니다.", NamedTextColor.RED);
        }
    }

    private void zoneTick() {
        if (phase < phases.size()) {
            Phase ph = phases.get(phase);
            phaseElapsed++;
            if (phaseElapsed <= ph.waitSec()) {
                curSize = fromSize;
                if (phaseElapsed == ph.waitSec() - 10) {
                    broadcast("10초 후 자기장이 줄어듭니다!", NamedTextColor.YELLOW);
                }
            } else if (phaseElapsed <= ph.waitSec() + ph.shrink()) {
                double t = (phaseElapsed - ph.waitSec()) / (double) Math.max(1, ph.shrink());
                curSize = fromSize + (toSize - fromSize) * t;
                if (phaseElapsed == ph.waitSec() + 1) {
                    broadcast("자기장이 줄어들기 시작했습니다!", NamedTextColor.RED);
                }
            } else {
                curSize = toSize;
                fromSize = toSize;
                phase++;
                phaseElapsed = 0;
                if (phase < phases.size()) {
                    toSize = initialSize * phases.get(phase).ratio();
                }
            }
        }
        if (border != null) {
            border.setSize(Math.max(2.0, curSize));
        }
    }

    // ------------------------------------------------------------
    // 전투
    // ------------------------------------------------------------
    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (!(e instanceof EntityDamageByEntityEvent be)) {
            return;
        }
        Player attacker = attackerOf(be.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        if (!isAlive(attacker) || elapsed < grace) {
            e.setCancelled(true);
            return;
        }
        lastAttacker.put(victim.getUniqueId(), attacker.getUniqueId());
    }

    @Override
    public void onLethal(Player p, EntityDamageEvent e) {
        Location l = p.getLocation();
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && !it.getType().isAir()) {
                l.getWorld().dropItemNaturally(l, it);
            }
        }
        p.getInventory().clear();

        UUID killerId = lastAttacker.remove(p.getUniqueId());
        Player killer = killerId == null ? null : Bukkit.getPlayer(killerId);
        if (killer != null && isAlive(killer)) {
            kills.merge(killerId, 1, Integer::sum);
            eliminate(p, killer.getName() + "님이 " + p.getName() + "님을 처치했습니다!");
        } else {
            eliminate(p, p.getName() + "님이 탈락했습니다.");
        }
    }

    @Override
    protected void onEnd() {
        if (kills.isEmpty()) {
            return;
        }
        List<Map.Entry<UUID, Integer>> top = new ArrayList<>(kills.entrySet());
        top.sort(Comparator.comparingInt((Map.Entry<UUID, Integer> en) -> en.getValue()).reversed());
        StringBuilder sb = new StringBuilder("처치 순위: ");
        for (int i = 0; i < Math.min(3, top.size()); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(Bukkit.getOfflinePlayer(top.get(i).getKey()).getName()).append(" ").append(top.get(i).getValue()).append("킬");
        }
        broadcast(sb.toString(), NamedTextColor.GOLD);
    }

    @Override
    protected void onCleanup() {
        for (UUID id : saved.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.setWorldBorder(null);
            }
        }
        forEachInventory(Inventory::clear);
    }

    @Override
    protected String statusLine(Player p) {
        String s = "생존 " + alive.size() + "명 | 처치 " + kills.getOrDefault(p.getUniqueId(), 0);
        if (elapsed < grace) {
            s += " | 보호 시간 " + (grace - elapsed) + "초";
        } else if (phase < phases.size()) {
            Phase ph = phases.get(phase);
            if (phaseElapsed <= ph.waitSec()) {
                s += " | 자기장 축소까지 " + fmtTime(ph.waitSec() - phaseElapsed);
            } else {
                s += " | 자기장 축소 중";
            }
        }
        return s;
    }
}
