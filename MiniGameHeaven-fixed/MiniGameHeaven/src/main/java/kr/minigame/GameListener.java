package kr.minigame;

import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;

/** 이벤트를 해당 플레이어가 속한 게임으로 전달 */
public final class GameListener implements Listener {

    private final MiniGamePlugin plugin;

    public GameListener(MiniGamePlugin plugin) {
        this.plugin = plugin;
    }

    private Game gameOf(Player p) {
        return plugin.manager().gameOf(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) {
            return;
        }
        Game g = gameOf(p);
        if (g == null) {
            return;
        }
        if (g.state() != Game.State.PLAYING || !g.isAlive(p)) {
            e.setCancelled(true);
            return;
        }
        g.onDamage(p, e);
        // 게임이 피해를 허용했고 그 피해로 죽는다면 죽음 화면 대신 탈락 처리
        if (!e.isCancelled() && p.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            g.onLethal(p, e);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        Game g = gameOf(e.getPlayer());
        if (g == null) {
            return;
        }
        if (g.state() == Game.State.PLAYING && g.isAlive(e.getPlayer()) && g.canBreak(e.getPlayer(), e.getBlock())) {
            e.setCancelled(false);
            e.setDropItems(false);
            e.setExpToDrop(0);
        } else {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        Game g = gameOf(e.getPlayer());
        if (g == null) {
            return;
        }
        if (!(g.state() == Game.State.PLAYING && g.isAlive(e.getPlayer()) && g.canPlace(e.getPlayer(), e.getBlock()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        Game g = gameOf(e.getPlayer());
        if (g != null && !g.allowItemDrop()) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p) {
            Game g = gameOf(p);
            if (g != null && !g.allowPickup()) {
                e.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p) {
            Game g = gameOf(p);
            if (g != null && !g.allowHunger()) {
                e.setCancelled(true);
                p.setFoodLevel(20);
            }
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) {
            Game g = gameOf(p);
            if (g != null && !g.allowInventory()) {
                e.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p) {
            Game g = gameOf(p);
            if (g != null && !g.allowInventory()) {
                e.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.manager().leave(e.getPlayer());
        plugin.parties().leave(e.getPlayer(), true);
    }

    @EventHandler
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        Game g = gameOf(e.getPlayer());
        if (g != null) {
            g.onToggleFlight(e.getPlayer(), e);
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        if (e.getEntity().getShooter() instanceof Player p) {
            Game g = gameOf(p);
            if (g != null && g.state() == Game.State.PLAYING) {
                g.onProjectileHit(e);
            }
        }
    }

    @EventHandler
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (e.getEntity() instanceof FallingBlock) {
            Game g = plugin.manager().gameOfEntity(e.getEntity());
            if (g != null) {
                g.onEntityChangeBlock(e);
            }
        }
    }
}
