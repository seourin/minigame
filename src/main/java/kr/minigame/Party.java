package kr.minigame;

import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 파티: 방장 1명 + 파티원, 그리고 아직 수락되지 않은 참가 요청 */
public final class Party {

    public final String name;
    UUID leader;
    final LinkedHashSet<UUID> members = new LinkedHashSet<>();
    /** 참가 요청자 -> 만료 시각(ms) */
    final Map<UUID, Long> requests = new HashMap<>();

    Party(String name, UUID leader) {
        this.name = name;
        this.leader = leader;
        this.members.add(leader);
    }

    public UUID leader() {
        return leader;
    }

    public boolean isLeader(Player p) {
        return p.getUniqueId().equals(leader);
    }

    public Set<UUID> members() {
        return Collections.unmodifiableSet(members);
    }

    public int size() {
        return members.size();
    }
}
