package kr.minigame;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** 파티 생성 / 참가 요청 / 수락 / 거절 / 나가기 (서버가 꺼지면 파티는 사라집니다) */
public final class PartyManager {

    private final MiniGamePlugin plugin;
    private final Map<String, Party> parties = new LinkedHashMap<>();
    private final Map<UUID, Party> byPlayer = new HashMap<>();

    public PartyManager(MiniGamePlugin plugin) {
        this.plugin = plugin;
    }

    private static String key(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    private int maxSize() {
        return plugin.getConfig().getInt("party.max-size", 8);
    }

    private long expireMillis() {
        return plugin.getConfig().getInt("party.request-expire-seconds", 60) * 1000L;
    }

    // ------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------
    public Party partyOf(Player p) {
        return byPlayer.get(p.getUniqueId());
    }

    public Party partyByName(String name) {
        return parties.get(key(name));
    }

    public Collection<String> partyNames() {
        List<String> list = new ArrayList<>();
        for (Party p : parties.values()) {
            list.add(p.name);
        }
        return list;
    }

    /** 방장에게 온 유효한(만료되지 않은) 참가 요청자 닉네임 목록 */
    public List<String> pendingNames(Party party) {
        List<String> list = new ArrayList<>();
        purgeExpired(party);
        for (UUID id : party.requests.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                list.add(p.getName());
            }
        }
        return list;
    }

    private void purgeExpired(Party party) {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = party.requests.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() < now) {
                it.remove();
            }
        }
    }

    private void broadcast(Party party, String text, NamedTextColor color) {
        Component c = MiniGamePlugin.pmsg(text, color);
        for (UUID id : party.members) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.sendMessage(c);
            }
        }
    }

    // ------------------------------------------------------------
    // 생성
    // ------------------------------------------------------------
    /** 성공하면 null, 실패하면 이유 */
    public String create(Player p, String name) {
        if (byPlayer.containsKey(p.getUniqueId())) {
            return "이미 파티에 속해 있습니다. 먼저 /파티나가기 를 입력하세요.";
        }
        if (!name.matches("[A-Za-z0-9가-힣_\\-]{1,16}")) {
            return "파티 이름은 16자 이내의 한글/영문/숫자/_/- 만 사용할 수 있습니다.";
        }
        if (parties.containsKey(key(name))) {
            return "이미 있는 파티 이름입니다.";
        }
        Party party = new Party(name, p.getUniqueId());
        parties.put(key(name), party);
        byPlayer.put(p.getUniqueId(), party);
        return null;
    }

    // ------------------------------------------------------------
    // 참가 요청 / 수락 / 거절
    // ------------------------------------------------------------
    public String requestJoin(Player p, String partyName) {
        if (byPlayer.containsKey(p.getUniqueId())) {
            return "이미 파티에 속해 있습니다. 먼저 /파티나가기 를 입력하세요.";
        }
        Party party = partyByName(partyName);
        if (party == null) {
            return "존재하지 않는 파티입니다.";
        }
        if (party.size() >= maxSize()) {
            return "파티가 가득 찼습니다. (최대 " + maxSize() + "명)";
        }
        Player leader = Bukkit.getPlayer(party.leader);
        if (leader == null) {
            return "방장이 접속 중이 아닙니다.";
        }
        purgeExpired(party);
        party.requests.put(p.getUniqueId(), System.currentTimeMillis() + expireMillis());

        Component msg = MiniGamePlugin.pmsg(p.getName() + "님이 파티 참가를 요청했습니다. ", NamedTextColor.YELLOW)
                .append(Component.text("[수락]", NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand("/파티수락 " + p.getName()))
                        .hoverEvent(HoverEvent.showText(Component.text("클릭하여 수락"))))
                .append(Component.text(" "))
                .append(Component.text("[거절]", NamedTextColor.RED)
                        .clickEvent(ClickEvent.runCommand("/파티거절 " + p.getName()))
                        .hoverEvent(HoverEvent.showText(Component.text("클릭하여 거절"))));
        leader.sendMessage(msg);
        return null;
    }

    private Player findRequester(Party party, String nick) {
        purgeExpired(party);
        for (UUID id : party.requests.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.getName().equalsIgnoreCase(nick)) {
                return p;
            }
        }
        return null;
    }

    public String accept(Player leader, String nick) {
        Party party = partyOf(leader);
        if (party == null) {
            return "파티에 속해 있지 않습니다.";
        }
        if (!party.isLeader(leader)) {
            return "방장만 수락할 수 있습니다.";
        }
        Player target = findRequester(party, nick);
        if (target == null) {
            return "'" + nick + "'님의 유효한 참가 요청이 없습니다. (요청은 "
                    + plugin.getConfig().getInt("party.request-expire-seconds", 60) + "초 뒤 만료됩니다)";
        }
        party.requests.remove(target.getUniqueId());
        if (byPlayer.containsKey(target.getUniqueId())) {
            return "그 플레이어는 이미 다른 파티에 속해 있습니다.";
        }
        if (party.size() >= maxSize()) {
            return "파티가 가득 찼습니다. (최대 " + maxSize() + "명)";
        }
        party.members.add(target.getUniqueId());
        byPlayer.put(target.getUniqueId(), party);
        broadcast(party, target.getName() + "님이 파티에 참가했습니다. (" + party.size() + "/" + maxSize() + ")", NamedTextColor.GREEN);
        target.sendMessage(MiniGamePlugin.pmsg("파티 '" + party.name + "'에 참가했습니다. 방장: " + leader.getName(), NamedTextColor.GREEN));
        return null;
    }

    public String decline(Player leader, String nick) {
        Party party = partyOf(leader);
        if (party == null) {
            return "파티에 속해 있지 않습니다.";
        }
        if (!party.isLeader(leader)) {
            return "방장만 거절할 수 있습니다.";
        }
        Player target = findRequester(party, nick);
        if (target == null) {
            return "'" + nick + "'님의 유효한 참가 요청이 없습니다.";
        }
        party.requests.remove(target.getUniqueId());
        target.sendMessage(MiniGamePlugin.pmsg("파티 '" + party.name + "' 참가 요청이 거절되었습니다.", NamedTextColor.RED));
        return null;
    }

    // ------------------------------------------------------------
    // 나가기
    // ------------------------------------------------------------
    /** 파티를 나간다. 방장이 나가면 다음 파티원이 방장이 되고, 마지막 사람이 나가면 파티가 사라진다. */
    public boolean leave(Player p, boolean quit) {
        // 이 플레이어가 보낸 요청은 모두 취소
        for (Party party : parties.values()) {
            party.requests.remove(p.getUniqueId());
        }
        Party party = byPlayer.remove(p.getUniqueId());
        if (party == null) {
            return false;
        }
        party.members.remove(p.getUniqueId());
        if (party.members.isEmpty()) {
            parties.remove(key(party.name));
            return true;
        }
        broadcast(party, p.getName() + "님이 파티를 " + (quit ? "떠났습니다. (접속 종료)" : "나갔습니다."), NamedTextColor.GRAY);
        if (party.leader.equals(p.getUniqueId())) {
            party.leader = party.members.iterator().next();
            Player nl = Bukkit.getPlayer(party.leader);
            String n = nl != null ? nl.getName() : "다음 파티원";
            broadcast(party, "방장이 " + n + "님으로 바뀌었습니다.", NamedTextColor.YELLOW);
        }
        return true;
    }
}
