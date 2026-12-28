package kr.minigame;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class MiniGamePlugin extends JavaPlugin {

    private GameManager manager;
    private PartyManager parties;
    private GameSelectGui gui;

    public static Component msg(String text, NamedTextColor color) {
        return Component.text("[미니게임] ", NamedTextColor.GOLD).append(Component.text(text, color));
    }

    public static Component pmsg(String text, NamedTextColor color) {
        return Component.text("[파티] ", NamedTextColor.AQUA).append(Component.text(text, color));
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new GameManager(this);
        manager.load();
        parties = new PartyManager(this);

        getServer().getPluginManager().registerEvents(new GameListener(this), this);

        PluginCommand cmd = getCommand("미니게임");
        if (cmd != null) {
            MiniGameCommand exec = new MiniGameCommand(this);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }
        GameSelectGui gui = new GameSelectGui(this);
        getServer().getPluginManager().registerEvents(gui, this);
        this.gui = gui;

        PartyCommands partyExec = new PartyCommands(this);
        for (String name : new String[]{"파티", "파티참가", "파티수락", "파티거절", "파티나가기"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(partyExec);
                pc.setTabCompleter(partyExec);
            }
        }
        getLogger().info("MiniGameHeaven 활성화 - 아레나 " + manager.arenas().size() + "개 로드");
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.shutdown();
        }
    }

    public GameManager manager() {
        return manager;
    }

    public PartyManager parties() {
        return parties;
    }

    public GameSelectGui gui() {
        return gui;
    }
}
