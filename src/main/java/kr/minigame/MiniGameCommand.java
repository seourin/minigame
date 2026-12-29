package kr.minigame;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /미니게임 (별칭: /mg) */
public final class MiniGameCommand implements CommandExecutor, TabCompleter {

    private static final List<String> PLAYER_SUBS = List.of("생성", "참가", "나가기", "목록", "도움말");
    private static final List<String> ADMIN_SUBS = List.of("아레나생성", "삭제", "위치1", "위치2", "스폰추가", "스폰초기화",
            "대기실", "인원", "로비설정", "아레나정보", "강제시작", "강제종료");
    private static final List<String> ARENA_ARG_SUBS = List.of("참가", "삭제", "위치1", "위치2", "스폰추가", "스폰초기화",
            "대기실", "인원", "아레나정보", "강제시작", "강제종료");

    private final MiniGamePlugin plugin;

    public MiniGameCommand(MiniGamePlugin plugin) {
        this.plugin = plugin;
    }

    private GameManager mgr() {
        return plugin.manager();
    }

    private static void say(CommandSender s, String text, NamedTextColor color) {
        s.sendMessage(MiniGamePlugin.msg(text, color));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            toLobby(sender);
            return true;
        }
        if (args[0].equals("도움말") || args[0].equalsIgnoreCase("help")) {
            help(sender);
            return true;
        }
        String sub = args[0];
        boolean admin = sender.hasPermission("minigame.admin");

        // ---- 일반 플레이어 명령
        switch (sub) {
            case "참가", "join" -> {
                if (!(sender instanceof Player p)) {
                    say(sender, "플레이어만 사용할 수 있습니다.", NamedTextColor.RED);
                    return true;
                }
                if (args.length < 2) {
                    say(sender, "사용법: /미니게임 참가 <아레나>", NamedTextColor.RED);
                    return true;
                }
                Arena a = mgr().arena(args[1]);
                if (a == null) {
                    say(sender, "존재하지 않는 아레나입니다. /미니게임 목록", NamedTextColor.RED);
                    return true;
                }
                String err = mgr().join(p, a);
                if (err != null) {
                    say(sender, err, NamedTextColor.RED);
                }
                return true;
            }
            case "나가기", "leave" -> {
                if (!(sender instanceof Player p)) {
                    say(sender, "플레이어만 사용할 수 있습니다.", NamedTextColor.RED);
                    return true;
                }
                if (mgr().gameOf(p) == null) {
                    say(sender, "참가 중인 미니게임이 없습니다.", NamedTextColor.RED);
                } else {
                    mgr().leave(p);
                }
                return true;
            }
            case "생성", "create" -> {
                // 인자 없이 /미니게임 생성 : 종류 선택 창 (인자가 있으면 관리자용 아레나 생성)
                if (args.length == 1) {
                    if (!(sender instanceof Player p)) {
                        say(sender, "플레이어만 사용할 수 있습니다.", NamedTextColor.RED);
                        return true;
                    }
                    if (mgr().gameOf(p) != null) {
                        say(sender, "이미 미니게임에 참가 중입니다. /미니게임 나가기", NamedTextColor.RED);
                        return true;
                    }
                    plugin.gui().open(p);
                    return true;
                }
            }
            case "목록", "list" -> {
                list(sender);
                return true;
            }
            default -> { }
        }

        // ---- 관리자 명령
        if (!admin) {
            say(sender, "권한이 없습니다.", NamedTextColor.RED);
            return true;
        }
        adminCommand(sender, sub, args);
        return true;
    }

    private void toLobby(CommandSender sender) {
        if (!(sender instanceof Player p)) {
            help(sender);
            return;
        }
        if (mgr().gameOf(p) != null) {
            say(sender, "게임 중에는 사용할 수 없습니다. 나가려면 /미니게임 나가기", NamedTextColor.RED);
            return;
        }
        Location lobby = mgr().lobby();
        if (lobby == null) {
            say(sender, "미니게임 로비가 아직 설정되지 않았습니다. 관리자에게 문의하세요.", NamedTextColor.RED);
            return;
        }
        p.teleport(lobby);
        say(sender, "미니게임 로비로 이동했습니다.", NamedTextColor.GREEN);
    }

    private void help(CommandSender s) {
        say(s, "/미니게임 : 로비로 이동   /미니게임 생성 : 게임 종류 선택 창(방장/개인)", NamedTextColor.YELLOW);
        say(s, "/미니게임 참가 <아레나>  /미니게임 나가기  /미니게임 목록", NamedTextColor.YELLOW);
        say(s, "/파티 [이름]  /파티참가 [이름]  /파티수락 [닉네임]  /파티나가기", NamedTextColor.YELLOW);
        if (s.hasPermission("minigame.admin")) {
            say(s, "[관리자] 아레나생성 <이름> <종류>, 삭제 <이름>, 위치1/위치2 <이름>, 스폰추가/스폰초기화 <이름>", NamedTextColor.AQUA);
            say(s, "[관리자] 대기실 <이름>, 인원 <이름> <최소> <최대>, 로비설정, 아레나정보 <이름>, 강제시작/강제종료 <이름>", NamedTextColor.AQUA);
            StringBuilder types = new StringBuilder("종류: ");
            for (GameType t : GameType.values()) {
                types.append(t.display).append("(").append(t.key).append(") ");
            }
            say(s, types.toString(), NamedTextColor.GRAY);
        }
    }

    private void list(CommandSender s) {
        if (mgr().arenas().isEmpty()) {
            say(s, "만들어진 아레나가 없습니다.", NamedTextColor.GRAY);
            return;
        }
        for (Arena a : mgr().arenas()) {
            String status;
            if (!a.isReady()) {
                status = "설정 중";
            } else {
                Game g = mgr().gameOfArena(a);
                status = g == null ? "대기 (0/" + a.maxPlayers + ")" : switch (g.state()) {
                    case WAITING -> "대기 (" + g.playerCount() + "/" + a.maxPlayers + ")";
                    case COUNTDOWN -> "곧 시작 (" + g.playerCount() + "/" + a.maxPlayers + ")";
                    case PLAYING -> "진행 중";
                    case ENDED -> "종료 중";
                };
            }
            say(s, a.name + " [" + a.type.display + "] - " + status, NamedTextColor.WHITE);
        }
    }

    private void adminCommand(CommandSender sender, String sub, String[] args) {
        switch (sub) {
            case "로비설정" -> {
                Player p = player(sender);
                if (p == null) {
                    return;
                }
                mgr().setLobby(p.getLocation());
                say(sender, "로비 위치를 현재 위치로 설정했습니다.", NamedTextColor.GREEN);
            }
            case "생성", "아레나생성" -> {
                if (args.length < 3) {
                    say(sender, "사용법: /미니게임 아레나생성 <이름> <종류>", NamedTextColor.RED);
                    return;
                }
                if (!args[1].matches("[A-Za-z0-9가-힣_\\-]+")) {
                    say(sender, "이름은 한글/영문/숫자/_/- 만 사용할 수 있습니다.", NamedTextColor.RED);
                    return;
                }
                if (mgr().arena(args[1]) != null) {
                    say(sender, "이미 있는 이름입니다.", NamedTextColor.RED);
                    return;
                }
                GameType type = GameType.parse(args[2]);
                if (type == null) {
                    say(sender, "알 수 없는 종류입니다. /미니게임 도움말", NamedTextColor.RED);
                    return;
                }
                mgr().createArena(args[1], type);
                say(sender, "아레나 '" + args[1] + "' (" + type.display + ") 생성! 이제 위치1, 위치2, 스폰추가를 설정하세요.", NamedTextColor.GREEN);
            }
            default -> arenaCommand(sender, sub, args);
        }
    }

    private void arenaCommand(CommandSender sender, String sub, String[] args) {
        if (!ARENA_ARG_SUBS.contains(sub)) {
            say(sender, "알 수 없는 명령입니다. /미니게임 도움말", NamedTextColor.RED);
            return;
        }
        if (args.length < 2) {
            say(sender, "아레나 이름을 입력해주세요.", NamedTextColor.RED);
            return;
        }
        Arena a = mgr().arena(args[1]);
        if (a == null) {
            say(sender, "존재하지 않는 아레나입니다.", NamedTextColor.RED);
            return;
        }
        switch (sub) {
            case "삭제" -> {
                mgr().deleteArena(a.name);
                say(sender, "아레나 '" + a.name + "'을(를) 삭제했습니다.", NamedTextColor.GREEN);
            }
            case "위치1", "위치2" -> {
                Player p = player(sender);
                if (p == null) {
                    return;
                }
                Location l = p.getLocation();
                int bx = l.getBlockX();
                int by = l.getBlockY();
                int bz = l.getBlockZ();
                // /미니게임 위치1 <이름> <x> <y> <z>  (각 좌표는 숫자 또는 ~숫자: 내가 서 있는 블록 기준 상대 좌표)
                if (args.length >= 5) {
                    try {
                        bx = (int) Math.floor(coord(args[2], l.getBlockX()));
                        by = (int) Math.floor(coord(args[3], l.getBlockY()));
                        bz = (int) Math.floor(coord(args[4], l.getBlockZ()));
                    } catch (NumberFormatException e) {
                        say(sender, "좌표는 숫자 또는 ~숫자 형식으로 입력해주세요. 예: /미니게임 위치1 이름 ~-21 ~0 ~-21", NamedTextColor.RED);
                        return;
                    }
                }
                if (a.worldName != null && !a.worldName.equals(l.getWorld().getName()) && (a.hasPos1 || a.hasPos2)) {
                    a.hasPos1 = false;
                    a.hasPos2 = false;
                    a.spawns.clear();
                }
                a.worldName = l.getWorld().getName();
                if (sub.equals("위치1")) {
                    a.x1 = bx;
                    a.y1 = by;
                    a.z1 = bz;
                    a.hasPos1 = true;
                } else {
                    a.x2 = bx;
                    a.y2 = by;
                    a.z2 = bz;
                    a.hasPos2 = true;
                }
                mgr().save();
                say(sender, sub + " 설정: " + bx + ", " + by + ", " + bz, NamedTextColor.GREEN);
            }
            case "스폰추가" -> {
                Player p = player(sender);
                if (p == null) {
                    return;
                }
                Location l = p.getLocation();
                Location spawn = l.clone();
                // /미니게임 스폰추가 <이름> <x> <y> <z> [방향(yaw)]  (숫자 또는 ~숫자: 내가 서 있는 블록 중앙 기준 상대 좌표)
                if (args.length >= 5) {
                    try {
                        double x = coord(args[2], l.getBlockX() + 0.5);
                        double y = coord(args[3], l.getBlockY());
                        double z = coord(args[4], l.getBlockZ() + 0.5);
                        float yaw = args.length >= 6 ? Float.parseFloat(args[5]) : l.getYaw();
                        spawn = new Location(l.getWorld(), x, y, z, yaw, 0f);
                    } catch (NumberFormatException e) {
                        say(sender, "좌표는 숫자 또는 ~숫자 형식으로 입력해주세요. 예: /미니게임 스폰추가 이름 ~14 ~22 ~0", NamedTextColor.RED);
                        return;
                    }
                }
                a.spawns.add(spawn);
                mgr().save();
                say(sender, "스폰 추가 (총 " + a.spawns.size() + "개)", NamedTextColor.GREEN);
            }
            case "스폰초기화" -> {
                a.spawns.clear();
                mgr().save();
                say(sender, "스폰을 모두 지웠습니다.", NamedTextColor.GREEN);
            }
            case "대기실" -> {
                Player p = player(sender);
                if (p == null) {
                    return;
                }
                a.waiting = p.getLocation();
                mgr().save();
                say(sender, "대기실 위치를 설정했습니다.", NamedTextColor.GREEN);
            }
            case "인원" -> {
                if (args.length < 4) {
                    say(sender, "사용법: /미니게임 인원 <이름> <최소> <최대>", NamedTextColor.RED);
                    return;
                }
                try {
                    int min = Integer.parseInt(args[2]);
                    int max = Integer.parseInt(args[3]);
                    if (min < 1 || max < min) {
                        say(sender, "최소는 1 이상, 최대는 최소 이상이어야 합니다.", NamedTextColor.RED);
                        return;
                    }
                    a.minPlayers = min;
                    a.maxPlayers = max;
                    mgr().save();
                    say(sender, "인원을 " + min + "~" + max + "명으로 설정했습니다.", NamedTextColor.GREEN);
                } catch (NumberFormatException e) {
                    say(sender, "숫자로 입력해주세요.", NamedTextColor.RED);
                }
            }
            case "아레나정보" -> {
                say(sender, a.name + " [" + a.type.display + "] 월드=" + a.worldName
                        + " 인원=" + a.minPlayers + "~" + a.maxPlayers
                        + " 스폰=" + a.spawns.size() + "개 대기실=" + (a.waiting != null ? "설정됨" : "없음"), NamedTextColor.WHITE);
                if (a.hasPos1 && a.hasPos2) {
                    say(sender, "영역: " + a.minX() + "," + a.minY() + "," + a.minZ() + " ~ "
                            + a.maxX() + "," + a.maxY() + "," + a.maxZ()
                            + " (" + a.sizeX() + "x" + (a.maxY() - a.minY() + 1) + "x" + a.sizeZ() + ")", NamedTextColor.WHITE);
                }
                if (!a.isReady()) {
                    say(sender, "아직 필요한 설정: " + String.join(", ", a.problems()), NamedTextColor.YELLOW);
                }
            }
            case "강제시작" -> {
                Game g = mgr().gameOfArena(a);
                if (g == null) {
                    say(sender, "참가자가 없습니다.", NamedTextColor.RED);
                } else {
                    g.forceStart();
                    say(sender, "게임을 강제로 시작했습니다.", NamedTextColor.GREEN);
                }
            }
            case "강제종료" -> {
                Game g = mgr().gameOfArena(a);
                if (g == null) {
                    say(sender, "진행 중인 게임이 없습니다.", NamedTextColor.RED);
                } else {
                    g.forceStop();
                    say(sender, "게임을 강제로 종료했습니다.", NamedTextColor.GREEN);
                }
            }
            default -> { }
        }
    }

    /** "~"(현재 위치), "~5"(현재 위치 +5), "100"(절대 좌표) */
    private static double coord(String s, double base) {
        if (s.startsWith("~")) {
            return s.length() == 1 ? base : base + Double.parseDouble(s.substring(1));
        }
        return Double.parseDouble(s);
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) {
            return p;
        }
        say(s, "플레이어만 사용할 수 있습니다.", NamedTextColor.RED);
        return null;
    }

    // ------------------------------------------------------------
    // 탭 완성
    // ------------------------------------------------------------
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(PLAYER_SUBS);
            if (sender.hasPermission("minigame.admin")) {
                out.addAll(ADMIN_SUBS);
            }
        } else if (args.length == 2 && ARENA_ARG_SUBS.contains(args[0])) {
            for (Arena a : mgr().arenas()) {
                out.add(a.name);
            }
        } else if (args.length == 3 && (args[0].equals("생성") || args[0].equals("아레나생성"))) {
            for (GameType t : GameType.values()) {
                out.add(t.display.replace(" ", ""));
            }
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }
}
