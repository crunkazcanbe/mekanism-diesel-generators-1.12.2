package com.jambonbeurre78.mdg.client;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.exhaust.ExhaustOutletBlock;
import com.jambonbeurre78.mdg.exhaust.ExhaustStackBlock;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * The plume at an engine's stack: light haze at idle, more and darker with load, a black puff while it accelerates;
 * a wall outlet blows it sideways; bigger engines, bigger plume. Turbines give a thin heat haze.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class ExhaustSmoke {
    private static double jetX, jetZ;

    private ExhaustSmoke() {}

    public static void tick(World world, @Nullable BlockPos stack, int feMax, boolean turbine, int smoke) {
        if (stack == null || !world.isRemote || smoke == 0) return;
        EntityPlayer player = Minecraft.getMinecraft().player;
        double amount = Config.SMOKE_AMOUNT;
        int dist = Config.SMOKE_DISTANCE;
        if (amount <= 0 || player == null || player.getDistanceSq(stack) > (double) dist * dist) return;
        IBlockState st = world.getBlockState(stack);
        if (!(st.getBlock() instanceof ExhaustStackBlock) && !(st.getBlock() instanceof ExhaustOutletBlock)) return;
        Random r = world.rand;
        double size = Math.max(1, Math.min(3, Math.sqrt(Math.max(1, feMax) / 8192.0)));
        double x = stack.getX() + 0.5, y = stack.getY() + 1.0, z = stack.getZ() + 0.5;
        jetX = jetZ = 0;
        if (st.getBlock() instanceof ExhaustOutletBlock) {
            EnumFacing f = st.getValue(ExhaustOutletBlock.FACING);
            x += f.getXOffset() * 0.55;
            z += f.getZOffset() * 0.55;
            y = stack.getY() + 0.5;
            double jet = 0.12 + 0.03 * smoke;
            jetX = f.getXOffset() * jet;
            jetZ = f.getZOffset() * jet;
        }
        if (turbine) {
            if (r.nextFloat() < 0.15f * smoke * amount) puff(world, r, EnumParticleTypes.SMOKE_NORMAL, x, y, z, 0.2 * size, 0.1, 0.02, true);
        } else if (smoke == ExhaustStackBlock.PUFFS) {
            int n = count(r, 14 * size * amount);
            for (int i = 0; i < n; i++) puff(world, r, EnumParticleTypes.SMOKE_LARGE, x, y, z, 0.5 * size, 0.2, 0.08, false);
            for (int i = 0; i < count(r, 1.5 * size * amount); i++) puff(world, r, EnumParticleTypes.SMOKE_NORMAL, x, y, z, 0.4 * size, 0.1, 0.04, true);
        } else {
            double load = (smoke - 1) / 5.0, body = (0.3 + 1.5 * load) * size;
            for (int i = 0; i < count(r, body * amount); i++)
                puff(world, r, EnumParticleTypes.SMOKE_NORMAL, x, y, z, 0.3 * size, 0.05 + 0.05 * load, 0.02 + 0.03 * load, true);
            double soot = (load * 3 + load * load * 9) * size;
            for (int i = 0; i < count(r, soot * amount); i++)
                puff(world, r, EnumParticleTypes.SMOKE_LARGE, x, y, z, 0.45 * size, 0.1 + 0.1 * load, 0.05 + 0.05 * load, false);
        }
    }

    private static int count(Random r, double mean) {
        int n = (int) mean;
        return n + (r.nextDouble() < mean - n ? 1 : 0);
    }

    private static void puff(World world, Random r, EnumParticleTypes type, double x, double y, double z, double spread, double up, double drift, boolean far) {
        double px = x + (r.nextDouble() - 0.5) * spread, pz = z + (r.nextDouble() - 0.5) * spread;
        double vx = (r.nextDouble() - 0.5) * 2 * drift + jetX, vz = (r.nextDouble() - 0.5) * 2 * drift + jetZ;
        double vy = up * (0.8 + 0.4 * r.nextDouble());
        world.spawnParticle(type, far, px, y, pz, vx, vy, vz);
    }
}
