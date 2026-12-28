package kr.minigame.games;

import kr.minigame.Arena;
import kr.minigame.Game;
import kr.minigame.MiniGamePlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 술래잡기(감염형): 술래에게 맞은 도망자는 술래가 된다.
 * 제한 시간 안에 도망자가 한 명이라도 살아남으면 도망자 승리, 전원이 잡히면 술래 승리.
 */
public final class TagGame extends Game {

    private final Set<UUID> taggers = new HashSet<>();
    private final Map<UUID, Long> frozenUntil = new HashMap<>();
    private int headStart;

    public TagGame(MiniGamePlugin plugin, Arena arena) {
        super(plugin, arena);
    }

    @Override
    protected int timeLimitSeconds() {
        return plugin.getConfig().getInt("tag.time-limit-seconds", 180);
    }

    private List<UUID> runners() {
        List<UUID> list = new ArrayList<>();
        for (UUID id : alive) {
            if (!taggers.contains(id)) {
                list.add(id);
            }
        }
        return list;
    }

    @Override
    protected void onStart() {
        taggers.clear();
        frozenUntil.clear();
        headStart = plugin.getConfig().getInt("tag.head-start-seconds", 10);
        int per = Math.max(1, plugin.getConfig().getInt("tag.players-per-tagger", 6));
        int n = Math.max(1, alive.size() / per);
        if (alive.size() > 1) {
            n = Math.min(n, alive.size() - 1);
        }
        List<UUID> list = new ArrayList<>(alive);
        Collections.shuffle(list, random);
        for (int i = 0; i < n; i++) {
            Player p = Bukkit.getPlayer(list.get(i));
            if (p != null) {
                makeTagger(p, headStart * 20);
            }
        }
        for (Player p : alivePlayers()) {
            if (!taggers.contains(p.getUniqueId())) {
                p.showTitle(Title.title(Component.text("도망치세요!", NamedTextColor.GREEN),
                        Component.text("술래에게 잡히면 술래가 됩니다", NamedTextColor.GRAY)));
            }
        }
        repeat(20L, this::boundsCheck);
    }

    private void makeTagger(Player p, int freezeTicks) {
        taggers.add(p.getUniqueId());
        ItemStack helmet = new ItemStack(Material.LEATHER_HELMET);
        LeatherArmorMeta meta = (LeatherArmorMeta) helmet.getItemMeta();
        meta.setColor(Color.RED);
        helmet.setItemMeta(meta);
        p.getInventory().setHelmet(helmet);
        p.setGlowing(true);
        if (plugin.getConfig().getBoolean("tag.tagger-speed", true)) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, false, false));
        }
        if (freezeTicks > 0) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, freezeTicks, 10, false, false));
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, freezeTicks, 0, false, false));
            frozenUntil.put(p.getUniqueId(), System.currentTimeMillis() + freezeTicks * 50L);
        }
        p.showTitle(Title.title(Component.text("당신은 술래!", NamedTextColor.RED),
                Component.text("도망자를 때려서 잡으세요", NamedTextColor.GRAY)));
    }

    private boolean frozen(Player p) {
        Long until = frozenUntil.get(p.getUniqueId());
        return until != null && System.currentTimeMillis() < until;
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        e.setCancelled(true);
        if (!(e instanceof EntityDamageByEntityEvent be)) {
            return;
        }
        Player attacker = attackerOf(be.getDamager());
        if (attacker == null || !taggers.contains(attacker.getUniqueId()) || taggers.contains(victim.getUniqueId())) {
            return;
        }
        if (elapsed < headStart || frozen(attacker) || !isAlive(attacker)) {
            return;
        }
        makeTagger(victim, plugin.getConfig().getInt("tag.freeze-ticks", 60));
        sound(Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f);
        broadcast(attacker.getName() + "님이 " + victim.getName() + "님을 잡았습니다! (남은 도망자 " + runners().size() + "명)",
                NamedTextColor.RED);
        checkWin();
    }

    /** 아레나 밖으로 나간 사람은 스폰으로 돌려보낸다 */
    private void boundsCheck() {
        if (state != State.PLAYING) {
            return;
        }
        for (Player p : alivePlayers()) {
            if (!arena.contains(p.getLocation())) {
                Location back = arena.spawns.get(random.nextInt(arena.spawns.size()));
                p.teleport(back);
                p.sendMessage(MiniGamePlugin.msg("경기장 밖으로 나갈 수 없습니다.", NamedTextColor.RED));
            }
        }
    }

    @Override
    protected void onPlayerRemoved(Player p, boolean wasAlive) {
        taggers.remove(p.getUniqueId());
        frozenUntil.remove(p.getUniqueId());
        // 술래가 모두 나갔다면 도망자 중에서 새로 뽑는다
        if (taggers.isEmpty()) {
            List<UUID> r = runners();
            if (!r.isEmpty()) {
                Player np = Bukkit.getPlayer(r.get(random.nextInt(r.size())));
                if (np != null) {
                    makeTagger(np, 60);
                    broadcast(np.getName() + "님이 새 술래가 되었습니다.", NamedTextColor.RED);
                }
            }
        }
    }

    @Override
    protected void checkWin() {
        if (state != State.PLAYING) {
            return;
        }
        if (alive.size() < 2) {
            end(new ArrayList<>(alive));
        } else if (runners().isEmpty()) {
            end(new ArrayList<>(taggers));
        }
    }

    @Override
    protected void onTimeUp() {
        List<UUID> r = runners();
        end(r.isEmpty() ? new ArrayList<>(taggers) : r);
    }

    @Override
    protected String statusLine(Player p) {
        String s = "도망자 " + runners().size() + " | 술래 " + taggers.size()
                + " | 남은 시간 " + fmtTime(timeLimitSeconds() - elapsed);
        if (elapsed < headStart) {
            s += " | 술래 출발까지 " + (headStart - elapsed) + "초";
        }
        return s;
    }
}
