package com.gene.cinematic.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 找地面高度：从 y+up 往下找第一个有碰撞箱的方块顶面。贴地印记、废铁落地都用它。 */
public final class Ground {
    private Ground() {}

    public static double top(double x, double y, double z, int up, int down) {
        return topOr(x, y, z, up, down, y);
    }

    /** 找不到地面时返回 fallback。 */
    public static double topOr(double x, double y, double z, int up, int down, double fallback) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return y;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = (int) Math.floor(y) + up;
        int bottom = (int) Math.floor(y) - down;
        for (int by = top; by >= bottom; by--) {
            m.set(bx, by, bz);
            BlockState st = level.getBlockState(m);
            if (st.isAir()) continue;
            VoxelShape shape = st.getCollisionShape(level, m);
            if (shape.isEmpty()) continue;
            return by + shape.max(Direction.Axis.Y);
        }
        return fallback;
    }

    /** 默认：上找 3 格、下找 8 格。 */
    public static double top(double x, double y, double z) {
        return top(x, y, z, 3, 8);
    }

    /** 方块亮度 0~1（废铁块的明暗）。 */
    public static float light(double x, double y, double z) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return 1f;
        int l = level.getMaxLocalRawBrightness(BlockPos.containing(x, y + 0.5, z));
        return 0.35f + 0.65f * (l / 15f);
    }
}
