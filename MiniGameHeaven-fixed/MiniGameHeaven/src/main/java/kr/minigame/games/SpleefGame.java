package kr.minigame.games;

import kr.minigame.Arena;
import kr.minigame.Game;
import kr.minigame.MiniGamePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Set;

/**
 * 눈 파기(Spleef): 눈 블록 바닥을 삽으로 파서 상대를 아래로 떨어뜨린다.
 * 아레나 영역 아래로 떨어지면 탈락, 마지막 생존자가 승리. 게임 후 바닥은 자동 복구.
 */
public final class SpleefGame extends Game {

    public SpleefGame(MiniGamePlugin plugin, Arena arena) {
        super(plugin, arena);
    }

    @Override
    protected boolean usesSnapshot() {
        return true;
    }

    @Override
    protected GameMode gameMode() {
        return GameMode.SURVIVAL; // 어드벤처 모드에서는 블록을 부술 수 없음
    }

    private Set<Material> floor() {
        return materials("spleef.floor-materials", List.of("SNOW_BLOCK"));
    }

    @Override
    protected void onStart() {
        ItemStack shovel = new ItemStack(Material.IRON_SHOVEL);
        ItemMeta meta = shovel.getItemMeta();
        meta.setUnbreakable(true);
        meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
        meta.displayName(Component.text("눈삽", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        shovel.setItemMeta(meta);

        int snowballs = plugin.getConfig().getInt("spleef.snowballs", 0);
        for (Player p : alivePlayers()) {
            p.getInventory().addItem(shovel.clone());
            if (snowballs > 0) {
                p.getInventory().addItem(new ItemStack(Material.SNOWBALL, Math.min(16, snowballs)));
            }
        }
        repeat(5L, this::fallCheck);
    }

    private void fallCheck() {
        if (state != State.PLAYING) {
            return;
        }
        for (Player p : alivePlayers()) {
            if (p.getLocation().getY() < arena.minY()) {
                eliminate(p, p.getName() + "님이 바닥 아래로 떨어졌습니다.");
            }
        }
    }

    @Override
    public boolean canBreak(Player p, Block b) {
        return arena.contains(b.getLocation()) && floor().contains(b.getType());
    }

    @Override
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball) || e.getHitBlock() == null) {
            return;
        }
        if (!plugin.getConfig().getBoolean("spleef.snowball-break", true)) {
            return;
        }
        Block b = e.getHitBlock();
        if (arena.contains(b.getLocation()) && floor().contains(b.getType())) {
            b.setType(Material.AIR, false);
            e.getEntity().remove();
        }
    }
}
