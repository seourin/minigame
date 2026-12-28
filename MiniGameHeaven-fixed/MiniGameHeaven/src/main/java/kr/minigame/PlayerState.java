package kr.minigame;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;

/** 게임 참가 전 플레이어 상태 저장/복구 */
public final class PlayerState {

    private final ItemStack[] contents;
    private final GameMode mode;
    private final Location location;
    private final double health;
    private final int food;
    private final float saturation;
    private final int level;
    private final float exp;
    private final Collection<PotionEffect> effects;
    private final boolean allowFlight;
    private final boolean glowing;

    private PlayerState(Player p) {
        ItemStack[] src = p.getInventory().getContents();
        this.contents = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) {
            this.contents[i] = src[i] == null ? null : src[i].clone();
        }
        this.mode = p.getGameMode();
        this.location = p.getLocation().clone();
        this.health = p.getHealth();
        this.food = p.getFoodLevel();
        this.saturation = p.getSaturation();
        this.level = p.getLevel();
        this.exp = p.getExp();
        this.effects = new ArrayList<>(p.getActivePotionEffects());
        this.allowFlight = p.getAllowFlight();
        this.glowing = p.isGlowing();
    }

    public static PlayerState capture(Player p) {
        return new PlayerState(p);
    }

    private static double maxHealth(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.MAX_HEALTH);
        return inst == null ? 20.0 : inst.getValue();
    }

    private static void clearEffects(Player p) {
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) {
            p.removePotionEffect(e.getType());
        }
    }

    /** 게임용으로 깨끗한 상태로 만든다 (인벤토리, 효과, 체력 초기화) */
    public static void prepare(Player p, GameMode gm) {
        p.getInventory().clear();
        clearEffects(p);
        p.setGameMode(gm);
        p.setAllowFlight(false);
        p.setFlying(false);
        p.setGlowing(false);
        p.setHealth(maxHealth(p));
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setLevel(0);
        p.setExp(0f);
        p.setFireTicks(0);
        p.setFallDistance(0f);
    }

    /** 저장해 둔 상태로 복구. 로비가 있으면 로비로, 없으면 원래 있던 위치로 이동 */
    public void restore(Player p, Location lobby) {
        p.getInventory().clear();
        p.getInventory().setContents(contents);
        clearEffects(p);
        p.addPotionEffects(effects);
        p.setGameMode(mode);
        p.setAllowFlight(allowFlight);
        if (!allowFlight) {
            p.setFlying(false);
        }
        p.setGlowing(glowing);
        p.setHealth(Math.max(1.0, Math.min(health, maxHealth(p))));
        p.setFoodLevel(food);
        p.setSaturation(saturation);
        p.setLevel(level);
        p.setExp(exp);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        p.setWorldBorder(null);
        p.teleport(lobby != null ? lobby : location);
    }
}
