package com.jambonbeurre78.mdg.exhaust;

import com.jambonbeurre78.mdg.Config;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

/**
 * An engine's exhaust: re-traces the pipes every 2 s, gives the efficiency, and when the fumes are not led to an open
 * stack makes engine-room haze and nausea / weakness (poison above 60 % load) around the leaks.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class GensetExhaustHandler {
    private ExhaustNetwork.Result cached;
    private int timer;
    private boolean dirty = true;

    public void markDirty() { dirty = true; }

    public double efficiency() { return cached == null ? 1 : cached.efficiency(); }

    public boolean polluting() { return cached != null && cached.polluting(); }

    public int silencers() { return cached == null ? 0 : cached.silencers; }

    @Nullable
    public BlockPos firstStack() { return cached != null && !cached.stacks.isEmpty() ? cached.stacks.get(0) : null; }

    public List<BlockPos> releasePoints(BlockPos outlet) {
        if (cached == null) return Collections.singletonList(outlet);
        if (!cached.polluting() && !cached.stacks.isEmpty()) return cached.stacks;
        if (!cached.leaks.isEmpty()) return cached.leaks;
        return cached.connected ? cached.stacks : Collections.singletonList(outlet);
    }

    public void tick(WorldServer world, BlockPos outlet, boolean running, double load, boolean accelerating) {
        if (dirty || ++timer >= 40) {
            cached = ExhaustNetwork.trace(world, outlet);
            timer = 0;
            dirty = false;
        }
        if (!running || !cached.polluting()) return;
        double radius = Config.POLLUTION_RADIUS;
        List<BlockPos> sources = cached.leaks.isEmpty() ? Collections.singletonList(outlet) : cached.leaks;
        if (!cached.stackOutside && cached.connected) sources = cached.stacks;
        double haze = Config.ROOM_SMOKE;
        long t = world.getTotalWorldTime();
        if (haze > 0 && t % 4 == 0) {
            double r = radius * (0.4 + 0.4 * load);
            for (BlockPos p : sources) {
                world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, p.getX() + 0.5, p.getY() - 1.0, p.getZ() + 0.5,
                        (int) Math.round((10 + 24 * load) * haze), r * 0.8, 1.5, r * 0.8, 0.003);
                world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, p.getX() + 0.5, p.getY() - 1.0, p.getZ() + 0.5,
                        (int) Math.round((3 + 6 * load) * haze), r * 0.8, 1.0, r * 0.8, 0.005);
            }
        }
        if (t % 20 != 0) return;
        for (BlockPos p : sources) {
            int puffs = (int) Math.round((6 + 6 * load) * haze);
            if (puffs > 0) world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5, puffs, 0.3, 0.2, 0.3, 0.01);
            if (!Config.POLLUTION) continue;
            AxisAlignedBB box = new AxisAlignedBB(p).grow(radius + 4 * load);
            for (EntityLivingBase e : world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
                e.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 120, 0, true, true));
                e.addPotionEffect(new PotionEffect(MobEffects.WEAKNESS, 120, 0, true, true));
                if (load > 0.6) e.addPotionEffect(new PotionEffect(MobEffects.POISON, 60, 0, true, true));
            }
        }
    }
}
