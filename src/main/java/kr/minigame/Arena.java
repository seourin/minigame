package kr.minigame;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/** 아레나 정보: 종류, 영역(위치1~위치2), 스폰, 대기실, 인원 */
public final class Arena {

    public final String name;
    public GameType type;
    public String worldName;
    public boolean hasPos1;
    public boolean hasPos2;
    public int x1, y1, z1, x2, y2, z2;
    public final List<Location> spawns = new ArrayList<>();
    public Location waiting;
    public int minPlayers;
    public int maxPlayers;

    public Arena(String name, GameType type) {
        this.name = name;
        this.type = type;
        this.minPlayers = type.defaultMin;
        this.maxPlayers = type.defaultMax;
    }

    public World world() {
        return worldName == null ? null : Bukkit.getWorld(worldName);
    }

    public int minX() { return Math.min(x1, x2); }
    public int maxX() { return Math.max(x1, x2); }
    public int minY() { return Math.min(y1, y2); }
    public int maxY() { return Math.max(y1, y2); }
    public int minZ() { return Math.min(z1, z2); }
    public int maxZ() { return Math.max(z1, z2); }
    public int sizeX() { return maxX() - minX() + 1; }
    public int sizeZ() { return maxZ() - minZ() + 1; }

    public boolean contains(Location l) {
        World w = world();
        if (w == null || l.getWorld() == null || !l.getWorld().equals(w)) {
            return false;
        }
        int x = l.getBlockX();
        int y = l.getBlockY();
        int z = l.getBlockZ();
        return x >= minX() && x <= maxX() && y >= minY() && y <= maxY() && z >= minZ() && z <= maxZ();
    }

    /** 설정이 덜 끝난 항목 목록 (비어 있으면 준비 완료) */
    public List<String> problems() {
        List<String> list = new ArrayList<>();
        if (world() == null) {
            list.add("월드");
        }
        if (!hasPos1) {
            list.add("위치1");
        }
        if (!hasPos2) {
            list.add("위치2");
        }
        if (spawns.isEmpty()) {
            list.add("스폰");
        }
        return list;
    }

    public boolean isReady() {
        return problems().isEmpty();
    }

    public Location waitingLocation() {
        return waiting != null ? waiting : spawns.get(0);
    }

    /** 탈락자가 관전할 위치 */
    public Location spectatorSpot() {
        return spawns.get(0).clone().add(0, 3, 0);
    }

    // ------------------------------------------------------------
    // 저장 / 불러오기 (위치는 문자열 "월드,x,y,z,yaw,pitch")
    // ------------------------------------------------------------
    static String locToString(Location l) {
        return l.getWorld().getName() + "," + l.getX() + "," + l.getY() + "," + l.getZ() + "," + l.getYaw() + "," + l.getPitch();
    }

    static Location stringToLoc(String s) {
        try {
            String[] p = s.split(",");
            World w = Bukkit.getWorld(p[0]);
            if (w == null) {
                return null;
            }
            return new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                    Float.parseFloat(p[4]), Float.parseFloat(p[5]));
        } catch (Exception e) {
            return null;
        }
    }

    public void save(ConfigurationSection s) {
        s.set("type", type.key);
        s.set("world", worldName);
        s.set("has-pos1", hasPos1);
        s.set("has-pos2", hasPos2);
        s.set("pos1", List.of(x1, y1, z1));
        s.set("pos2", List.of(x2, y2, z2));
        List<String> sp = new ArrayList<>();
        for (Location l : spawns) {
            sp.add(locToString(l));
        }
        s.set("spawns", sp);
        s.set("waiting", waiting == null ? null : locToString(waiting));
        s.set("min-players", minPlayers);
        s.set("max-players", maxPlayers);
    }

    public static Arena load(String name, ConfigurationSection s) {
        GameType type = GameType.parse(s.getString("type"));
        if (type == null) {
            return null;
        }
        Arena a = new Arena(name, type);
        a.worldName = s.getString("world");
        a.hasPos1 = s.getBoolean("has-pos1");
        a.hasPos2 = s.getBoolean("has-pos2");
        List<Integer> p1 = s.getIntegerList("pos1");
        List<Integer> p2 = s.getIntegerList("pos2");
        if (p1.size() == 3) {
            a.x1 = p1.get(0);
            a.y1 = p1.get(1);
            a.z1 = p1.get(2);
        }
        if (p2.size() == 3) {
            a.x2 = p2.get(0);
            a.y2 = p2.get(1);
            a.z2 = p2.get(2);
        }
        for (String str : s.getStringList("spawns")) {
            Location l = stringToLoc(str);
            if (l != null) {
                a.spawns.add(l);
            }
        }
        String w = s.getString("waiting");
        a.waiting = w == null ? null : stringToLoc(w);
        a.minPlayers = s.getInt("min-players", type.defaultMin);
        a.maxPlayers = s.getInt("max-players", type.defaultMax);
        return a;
    }
}
