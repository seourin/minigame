package kr.minigame.games;

import kr.minigame.Arena;
import kr.minigame.Game;
import kr.minigame.MiniGamePlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * TNT 런: 밟은 바닥이 잠시 뒤 사라진다. 아레나 영역 아래로 떨어지면 탈락.
 * 바닥은 모래/자갈 같은 블록으로 만들고 그 아래에 TNT를 깔면 고전 방식이 된다.
 * 더블 점프 지원, 게임 후 바닥 자동 복구.
 */
public final class TntRunGame extends Game {

    private final Set<Long> pending = new HashSet<>();
    private final Map<UUID, Integer> jumps = new HashMap<>();

    public TntRunGame(MiniGamePlugin plugin, Arena arena) {
        super(plugin, arena);
    }

    @Override
    protected boolean usesSnapshot() {
        return true;
    }

    @Override
    protected void onStart() {
        pending.clear();
        jumps.clear();
        if (plugin.getConfig().getBoolean("tnt-run.double-jump", true)) {
            int n = plugin.getConfig().getInt("tnt-run.double-jumps", 5);
            for (Player p : alivePlayers()) {
                jumps.put(p.getUniqueId(), n);
                p.setAllowFlight(true);
            }
        }
        repeat(2L, this::floorTick);
    }

    private void floorTick() {
        if (state != State.PLAYING) {
            return;
        }
        Set<Material> floor = materials("tnt-run.floor-materials", List.of("SAND", "RED_SAND", "GRAVEL"));
        long delay = plugin.getConfig().getInt("tnt-run.remove-delay-ticks", 10);
        boolean removeTnt = plugin.getConfig().getBoolean("tnt-run.remove-tnt-below", true);
        double[] offsets = {-0.3, 0.3};

        for (Player p : alivePlayers()) {
            Location l = p.getLocation();
            if (l.getY() < arena.minY() - 1) {
                eliminate(p, p.getName() + "님이 떨어졌습니다.");
                continue;
            }
            int by = (int) Math.floor(l.getY() - 0.1);
            for (double dx : offsets) {
                for (double dz : offsets) {
                    Block b = l.getWorld().getBlockAt((int) Math.floor(l.getX() + dx), by, (int) Math.floor(l.getZ() + dz));
                    if (!floor.contains(b.getType()) || !arena.contains(b.getLocation())) {
                        continue;
                    }
                    long key = b.getBlockKey();
                    if (!pending.add(key)) {
                        continue;
                    }
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        pending.remove(key);
                        if (state != State.PLAYING) {
                            return;
                        }
                        b.setType(Material.AIR, false);
                        if (removeTnt) {
                            Block below = b.getRelative(BlockFace.DOWN);
                            if (below.getType() == Material.TNT) {
                                below.setType(Material.AIR, false);
                            }
                        }
                    }, delay);
                }
            }
        }
    }

    @Override
    public void onToggleFlight(Player p, PlayerToggleFlightEvent e) {
        if (state != State.PLAYING || !isAlive(p)) {
            return;
        }
        if (!e.isFlying()) {
            return;
        }
        e.setCancelled(true);
        UUID id = p.getUniqueId();
        int left = jumps.getOrDefault(id, 0);
        p.setFlying(false);
        p.setAllowFlight(false);
        if (left <= 0) {
            return;
        }
        jumps.put(id, left - 1);

        Vector v = p.getLocation().getDirection().setY(0);
        if (v.lengthSquared() > 0) {
            v.normalize().multiply(0.5);
        }
        v.setY(0.85);
        p.setVelocity(v);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 1.0f, 1.2f);

        if (left - 1 > 0) {
            long cd = plugin.getConfig().getInt("tnt-run.double-jump-cooldown-ticks", 30);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (state == State.PLAYING && isAlive(p) && p.isOnline()) {
                    p.setAllowFlight(true);
                }
            }, cd);
        }
    }

    @Override
    protected String statusLine(Player p) {
        String s = "생존 " + alive.size() + "명 | 경과 " + fmtTime(elapsed);
        if (plugin.getConfig().getBoolean("tnt-run.double-jump", true)) {
            s += " | 더블 점프 " + jumps.getOrDefault(p.getUniqueId(), 0) + "회";
        }
        return s;
    }
}
