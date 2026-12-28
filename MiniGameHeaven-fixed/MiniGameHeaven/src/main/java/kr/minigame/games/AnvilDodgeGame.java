package kr.minigame.games;

import kr.minigame.Arena;
import kr.minigame.Game;
import kr.minigame.MiniGamePlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 모루 피하기: 아레나 영역의 맨 위(위치1/2 중 높은 Y)에서 모루가 떨어진다.
 * 모루에 맞거나 아레나 아래로 떨어지면 탈락, 마지막 생존자가 승리.
 */
public final class AnvilDodgeGame extends Game {

    private int acc = 0;

    public AnvilDodgeGame(MiniGamePlugin plugin, Arena arena) {
        super(plugin, arena);
    }

    @Override
    protected void onStart() {
        acc = 0;
        repeat(2L, this::spawnTick);
    }

    private void spawnTick() {
        if (state != State.PLAYING) {
            return;
        }
        FileConfiguration c = plugin.getConfig();
        double start = c.getDouble("anvil.start-interval-ticks", 20);
        double min = c.getDouble("anvil.min-interval-ticks", 4);
        double dec = c.getDouble("anvil.interval-decrease-per-second", 0.4);
        double interval = Math.max(min, start - dec * elapsed);
        acc += 2;
        if (acc < interval) {
            return;
        }
        acc = 0;

        int count = 1 + elapsed / Math.max(1, c.getInt("anvil.extra-anvil-every-seconds", 20));
        double targetChance = c.getDouble("anvil.target-chance", 0.3);
        World w = arena.world();
        if (w == null) {
            return;
        }
        List<Player> targets = alivePlayers();
        for (int i = 0; i < count; i++) {
            double x;
            double z;
            if (!targets.isEmpty() && random.nextDouble() < targetChance) {
                Location l = targets.get(random.nextInt(targets.size())).getLocation();
                x = l.getX() + (random.nextDouble() - 0.5);
                z = l.getZ() + (random.nextDouble() - 0.5);
            } else {
                x = arena.minX() + random.nextDouble() * arena.sizeX();
                z = arena.minZ() + random.nextDouble() * arena.sizeZ();
            }
            Location spawn = new Location(w, x, arena.maxY() + 1.0, z);
            FallingBlock fb = w.spawnFallingBlock(spawn, Material.ANVIL.createBlockData());
            fb.setHurtEntities(true);
            fb.setDropItem(false);
            entities.add(fb.getUniqueId());
        }
    }

    @Override
    protected void onSecond() {
        // 추락 탈락
        for (Player p : alivePlayers()) {
            if (p.getLocation().getY() < arena.minY() - 1) {
                eliminate(p, p.getName() + "님이 추락했습니다.");
            }
        }
        // 너무 아래로 떨어졌거나 사라진 모루 정리
        for (UUID id : new ArrayList<>(entities)) {
            Entity en = Bukkit.getEntity(id);
            if (en == null || en.isDead()) {
                entities.remove(id);
            } else if (en.getLocation().getY() < arena.minY() - 5) {
                en.remove();
                entities.remove(id);
            }
        }
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        e.setCancelled(true);
        if (e.getCause() == EntityDamageEvent.DamageCause.FALLING_BLOCK) {
            eliminate(victim, victim.getName() + "님이 모루에 맞았습니다!");
        }
    }

    /** 모루가 바닥에 닿아도 블록이 남지 않게 제거 */
    @Override
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        e.setCancelled(true);
        entities.remove(e.getEntity().getUniqueId());
        e.getEntity().remove();
    }
}
