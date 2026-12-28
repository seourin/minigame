package kr.minigame;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /파티, /파티참가, /파티수락, /파티거절, /파티나가기 */
public final class PartyCommands implements CommandExecutor, TabCompleter {

    private final MiniGamePlugin plugin;

    public PartyCommands(MiniGamePlugin plugin) {
        this.plugin = plugin;
    }

    private PartyManager pm() {
        return plugin.parties();
    }

    private static void say(Player p, String text, NamedTextColor color) {
        p.sendMessage(MiniGamePlugin.pmsg(text, color));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(MiniGamePlugin.pmsg("플레이어만 사용할 수 있습니다.", NamedTextColor.RED));
            return true;
        }
        switch (command.getName()) {
            case "파티" -> {
                if (args.length == 0) {
                    info(p);
                    return true;
                }
                String err = pm().create(p, args[0]);
                if (err != null) {
                    say(p, err, NamedTextColor.RED);
                } else {
                    say(p, "파티 '" + args[0] + "'을(를) 만들었습니다. 당신이 방장입니다.", NamedTextColor.GREEN);
                    say(p, "다른 사람은 /파티참가 " + args[0] + " 로 요청할 수 있고, /파티수락 [닉네임] 으로 받아주세요.", NamedTextColor.GRAY);
                }
            }
            case "파티참가" -> {
                if (args.length < 1) {
                    say(p, "사용법: /파티참가 [파티이름]", NamedTextColor.RED);
                    return true;
                }
                String err = pm().requestJoin(p, args[0]);
                if (err != null) {
                    say(p, err, NamedTextColor.RED);
                } else {
                    say(p, "파티 '" + args[0] + "' 방장에게 참가 요청을 보냈습니다. 수락을 기다려주세요.", NamedTextColor.GREEN);
                }
            }
            case "파티수락" -> {
                if (args.length < 1) {
                    say(p, "사용법: /파티수락 [보낸 사람 닉네임]", NamedTextColor.RED);
                    return true;
                }
                String err = pm().accept(p, args[0]);
                if (err != null) {
                    say(p, err, NamedTextColor.RED);
                }
            }
            case "파티거절" -> {
                if (args.length < 1) {
                    say(p, "사용법: /파티거절 [보낸 사람 닉네임]", NamedTextColor.RED);
                    return true;
                }
                String err = pm().decline(p, args[0]);
                if (err != null) {
                    say(p, err, NamedTextColor.RED);
                } else {
                    say(p, args[0] + "님의 요청을 거절했습니다.", NamedTextColor.YELLOW);
                }
            }
            case "파티나가기" -> {
                if (pm().leave(p, false)) {
                    say(p, "파티를 나갔습니다.", NamedTextColor.YELLOW);
                } else {
                    say(p, "파티에 속해 있지 않습니다.", NamedTextColor.RED);
                }
            }
            default -> { }
        }
        return true;
    }

    private void info(Player p) {
        Party party = pm().partyOf(p);
        if (party == null) {
            say(p, "/파티 [파티이름] : 파티 만들기 (만든 사람이 방장)", NamedTextColor.YELLOW);
            say(p, "/파티참가 [파티이름] : 참가 요청 보내기  /파티수락 [닉네임] : 요청 수락 (방장)", NamedTextColor.YELLOW);
            say(p, "/파티나가기 : 파티 나가기  /미니게임 생성 : 방장이 미니게임 고르기", NamedTextColor.YELLOW);
            return;
        }
        List<String> names = new ArrayList<>();
        for (UUID id : party.members()) {
            Player m = Bukkit.getPlayer(id);
            String n = m != null ? m.getName() : Bukkit.getOfflinePlayer(id).getName();
            names.add(id.equals(party.leader()) ? n + "(방장)" : n);
        }
        say(p, "파티 '" + party.name + "' - " + String.join(", ", names), NamedTextColor.AQUA);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!(sender instanceof Player p) || args.length != 1) {
            return out;
        }
        switch (command.getName()) {
            case "파티참가" -> out.addAll(pm().partyNames());
            case "파티수락", "파티거절" -> {
                Party party = pm().partyOf(p);
                if (party != null && party.isLeader(p)) {
                    out.addAll(pm().pendingNames(party));
                }
            }
            default -> { }
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }
}
