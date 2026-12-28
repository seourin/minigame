package kr.minigame;

import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

/** 게임 시작 전 아레나 블록을 저장해 두었다가 게임이 끝나면 되돌린다. */
public final class ArenaSnapshot {

    private final World world;
    private final int minX, minY, minZ, sx, sy, sz;
    private final BlockData[] data;

    private ArenaSnapshot(World world, int minX, int minY, int minZ, int sx, int sy, int sz) {
        this.world = world;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.data = new BlockData[sx * sy * sz];
    }

    /** 영역이 너무 크면 null */
    public static ArenaSnapshot capture(Arena a, long maxBlocks) {
        World w = a.world();
        if (w == null) {
            return null;
        }
        long volume = (long) a.sizeX() * (a.maxY() - a.minY() + 1) * a.sizeZ();
        if (volume > maxBlocks) {
            return null;
        }
        ArenaSnapshot s = new ArenaSnapshot(w, a.minX(), a.minY(), a.minZ(),
                a.sizeX(), a.maxY() - a.minY() + 1, a.sizeZ());
        for (int x = 0; x < s.sx; x++) {
            for (int y = 0; y < s.sy; y++) {
                for (int z = 0; z < s.sz; z++) {
                    s.data[(x * s.sy + y) * s.sz + z] = w.getBlockAt(s.minX + x, s.minY + y, s.minZ + z).getBlockData();
                }
            }
        }
        return s;
    }

    public void restore() {
        for (int x = 0; x < sx; x++) {
            for (int y = 0; y < sy; y++) {
                for (int z = 0; z < sz; z++) {
                    Block b = world.getBlockAt(minX + x, minY + y, minZ + z);
                    BlockData want = data[(x * sy + y) * sz + z];
                    if (!b.getBlockData().equals(want)) {
                        b.setBlockData(want, false);
                    }
                }
            }
        }
    }
}
