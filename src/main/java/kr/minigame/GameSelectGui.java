package kr.minigame;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** /미니게임 생성 : 미니게임 종류를 고르는 선택 창. 클릭하면 해당 게임이 준비(방장+파티원 참가)된다. */
public final class GameSelectGui implements Listener {

    private static final int FIRST_SLOT = 11; // 27칸 창의 가운데 줄

    private static final class Holder implements InventoryHolder {
        private Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final MiniGamePlugin plugin;

    public GameSelectGui(MiniGamePlugin plugin) {
        this.plugin = plugin;
    }

    private static Component text(String s, NamedTextColor c) {
        return Component.text(s, c).decoration(TextDecoration.ITALIC, false);
    }

    public void open(Player p) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text("미니게임 선택", NamedTextColor.DARK_GREEN));
        holder.inv = inv;

        ItemStack filler = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta fm = filler.getItemMeta();
        fm.displayName(Component.text(" "));
        filler.setItemMeta(fm);
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, filler);
        }

        GameType[] types = GameType.values();
        for (int i = 0; i < types.length; i++) {
            inv.setItem(FIRST_SLOT + i, icon(types[i], p));
        }
        p.openInventory(inv);
    }

    private ItemStack icon(GameType t, Player p) {
        Material m = switch (t) {
            case ANVIL -> Material.ANVIL;
            case SPLEEF -> Material.SNOW_BLOCK;
            case TNT_RUN -> Material.TNT;
            case TAG -> Material.LEATHER_HELMET;
            case BATTLE_ROYALE -> Material.DIAMOND_SWORD;
        };
        String desc = switch (t) {
            case ANVIL -> "하늘에서 떨어지는 모루를 피하세요!";
            case SPLEEF -> "눈 바닥을 파서 상대를 떨어뜨리세요!";
            case TNT_RUN -> "밟은 바닥이 사라집니다. 끝까지 달리세요!";
            case TAG -> "술래에게 잡히면 술래가 됩니다.";
            case BATTLE_ROYALE -> "장비를 모으고 마지막 1인이 되세요!";
        };

        int ready = 0;
        Arena sample = null;
        for (Arena a : plugin.manager().arenas()) {
            if (a.type == t && a.isReady()) {
                ready++;
                if (sample == null) {
                    sample = a;
                }
            }
        }

        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(t.display, NamedTextColor.GOLD)
                .decoration(TextDecoration.BOLD, true).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        lore.add(text(desc, NamedTextColor.GRAY));
        lore.add(Component.empty());
        if (sample != null) {
            lore.add(text("인원: " + sample.minPlayers + "~" + sample.maxPlayers + "명", NamedTextColor.WHITE));
            lore.add(text("사용 가능한 아레나: " + ready + "개", NamedTextColor.AQUA));
            Party party = plugin.parties().partyOf(p);
            if (party != null) {
                lore.add(text("파티 '" + party.name + "' (" + party.size() + "명)과 함께 참가합니다.", NamedTextColor.YELLOW));
            }
            lore.add(Component.empty());
            lore.add(text("클릭하여 게임 준비", NamedTextColor.GREEN));
        } else {
            lore.add(text("사용 가능한 아레나가 없습니다.", NamedTextColor.RED));
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        it.setItemMeta(meta);
        return it;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        int idx = e.getSlot() - FIRST_SLOT;
        GameType[] types = GameType.values();
        if (idx < 0 || idx >= types.length) {
            return;
        }
        GameType type = types[idx];
        p.closeInventory();
        Bukkit.getScheduler().runTask(plugin, () -> {
            String err = plugin.manager().prepare(p, type);
            if (err != null) {
                p.sendMessage(MiniGamePlugin.msg(err, NamedTextColor.RED));
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }
}
