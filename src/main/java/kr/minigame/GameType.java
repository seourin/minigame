package kr.minigame;

import java.util.Locale;

/** 미니게임 종류 */
public enum GameType {
    ANVIL("anvil", "모루 피하기", 2, 16),
    SPLEEF("spleef", "눈 파기", 2, 16),
    TNT_RUN("tntrun", "TNT 런", 2, 16),
    TAG("tag", "술래잡기", 3, 16),
    BATTLE_ROYALE("br", "배틀로얄", 2, 32);

    public final String key;
    public final String display;
    public final int defaultMin;
    public final int defaultMax;

    GameType(String key, String display, int defaultMin, int defaultMax) {
        this.key = key;
        this.display = display;
        this.defaultMin = defaultMin;
        this.defaultMax = defaultMax;
    }

    private static String norm(String s) {
        return s.replace(" ", "").toLowerCase(Locale.ROOT);
    }

    /** 영문 키, 한글 이름(띄어쓰기 무관) 모두 인식 */
    public static GameType parse(String s) {
        if (s == null) {
            return null;
        }
        String n = norm(s);
        for (GameType t : values()) {
            if (norm(t.key).equals(n) || norm(t.display).equals(n) || t.name().toLowerCase(Locale.ROOT).equals(n)) {
                return t;
            }
        }
        return null;
    }
}
