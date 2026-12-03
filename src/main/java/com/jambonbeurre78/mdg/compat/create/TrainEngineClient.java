package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.client.LoopSound;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.registry.ModSounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.entity.EntityContraptionTrain;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * Locomotive engine sound and smoke on Create Legacy+ trains (client): every train whose contraption holds a
 * locomotive engine runs the engine's start sound once, then notch loops chosen from the train's speed (top speed =
 * top notch) and acceleration (accelerating = top notch, as a driver opens up); smoke at the train's exhaust stacks
 * (or the engine when there are none). The engine's position follows the carriage (contraption block rotated by the
 * train's yaw). 1.12.2 port of upstream TrainEngineClient (there a Create MovementBehaviour; Create Legacy+ has none,
 * so this scans the loaded trains). Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
@SideOnly(Side.CLIENT)
public final class TrainEngineClient {
    private static final int HOLD_TICKS = 20;
    /** Create Legacy+ train top speed, blocks per tick (EntityContraptionTrain.TOP_SPEED) */
    private static final double TOP_SPEED = 0.35;
    private static final Map<EntityContraptionTrain, State> TRAINS = new WeakHashMap<>();

    private TrainEngineClient() {}

    private static final class State {
        TrainEngineBlock.Engine engine;
        BlockPos engineLocal;
        java.util.List<BlockPos> exhausts = new java.util.ArrayList<>();
        int blockCount = -1;
        Vec3d pos = Vec3d.ZERO;
        double speed, accel, lastSpeed;
        int notch, target, hold, startLeft, loopDelay;
        long lastTick;
        @Nullable Follow loop, oneShot;
        String loopName = "";
    }

    private static final class Follow extends LoopSound {
        private final State owner;

        Follow(SoundEvent ev, State owner, boolean loop, boolean fadeIn) {
            super(ev, owner.pos, 1f, loop, fadeIn);
            this.owner = owner;
        }

        @Override
        public void update() {
            this.xPosF = (float) owner.pos.x;
            this.yPosF = (float) owner.pos.y;
            this.zPosF = (float) owner.pos.z;
            World w = Minecraft.getMinecraft().world;
            if (w == null || owner.lastTick + 3 < w.getTotalWorldTime()) fadeOut();
            super.update();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.isGamePaused()) return;
        for (Entity ent : mc.world.loadedEntityList) {
            if (!(ent instanceof EntityContraptionTrain)) continue;
            EntityContraptionTrain t = (EntityContraptionTrain) ent;
            if (t.contraption == null) continue;
            State s = TRAINS.computeIfAbsent(t, k -> new State());
            scan(t, s);
            if (s.engine != null) tickEngine(mc.world, t, s);
        }
        for (Iterator<Map.Entry<EntityContraptionTrain, State>> it = TRAINS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<EntityContraptionTrain, State> en = it.next();
            if (((Entity) en.getKey()).isDead) {
                stopAll(en.getValue());
                it.remove();
            }
        }
    }

    /** find the engine and exhausts (again when the contraption's block count changes) */
    private static void scan(EntityContraptionTrain t, State s) {
        Map<BlockPos, IBlockState> blocks = t.contraption.blocks;
        if (blocks.size() == s.blockCount) return;
        s.blockCount = blocks.size();
        TrainEngineBlock.Engine was = s.engine;
        s.engine = null;
        s.exhausts.clear();
        for (Map.Entry<BlockPos, IBlockState> b : blocks.entrySet()) {
            if (b.getValue().getBlock() instanceof TrainEngineBlock && s.engine == null) {
                s.engine = b.getValue().getValue(TrainEngineBlock.ENGINE);
                s.engineLocal = b.getKey();
            } else if (b.getValue().getBlock() instanceof TrainExhaustBlock) s.exhausts.add(b.getKey());
        }
        if (was != s.engine) {
            stopAll(s);
            s.startLeft = 0;
            s.notch = 0;
        }
    }

    /** contraption-local block -> world (the train renders: translate to the entity, yaw theta, -0.5) */
    private static Vec3d world(EntityContraptionTrain t, BlockPos p) {
        double r = Math.toRadians(t.theta), c = Math.cos(r), sn = Math.sin(r);
        double x = p.getX(), z = p.getZ();
        Entity e = t;          // MC fields through Entity: reobf maps them only with a Minecraft owner class
        return new Vec3d(e.posX + x * c + z * sn, e.posY + p.getY(), e.posZ - x * sn + z * c);
    }

    private static void tickEngine(World w, EntityContraptionTrain t, State s) {
        MachineType type = s.engine.type;
        s.pos = world(t, s.engineLocal);
        s.lastTick = w.getTotalWorldTime();
        double v = Math.abs(t.speed);
        s.accel += ((v - s.lastSpeed) - s.accel) * 0.1;
        s.lastSpeed = v;
        s.speed += (v - s.speed) * 0.2;
        if (s.oneShot == null && s.loop == null && s.startLeft == 0) {
            s.oneShot = play(s, "start", false, false);
            s.startLeft = Math.max(1, type.startTicks);
        }
        boolean puffs;
        if (s.startLeft > 1) {
            s.startLeft--;
            puffs = true;
        } else {
            s.startLeft = 1;
            int top = type.notches().size() - 1;
            double frac = Math.min(1, s.speed / TOP_SPEED);
            int want = s.accel > 2e-4 ? top : s.speed > 0.005 && s.accel > -2e-4 ? Math.max(1, (int) Math.round(frac * top)) : 0;
            s.target = want;
            if (s.hold > 0) s.hold--;
            if (s.hold == 0 && s.notch != s.target) {
                int n = s.notch + Integer.signum(s.target - s.notch);
                if (s.notch == 0 && n > 0) {
                    cutOneShot(s);
                    s.oneShot = play(s, "rampup", false, false);
                    s.loopDelay = Math.max(0, type.rampUpTicks - 10);
                    fadeLoop(s);
                } else if (s.notch > 0 && n == 0) {
                    cutOneShot(s);
                    s.oneShot = play(s, "rampdown", false, false);
                    s.loopDelay = Math.max(0, type.rampDownTicks - 10);
                    fadeLoop(s);
                }
                s.notch = n;
                s.hold = HOLD_TICKS;
            }
            if (s.loopDelay > 0) s.loopDelay--;
            else ensureLoop(s, type.notches().get(type.soundNotch(s.notch)) + "_loop");
            puffs = s.accel > 2e-4 && s.notch < s.target;
        }
        double load = (double) s.notch / Math.max(1, type.notches().size() - 1);
        if (s.exhausts.isEmpty()) smoke(w, s.pos, load, puffs);
        else for (BlockPos p : s.exhausts) smoke(w, world(t, p), load, puffs);
    }

    private static void smoke(World w, Vec3d at, double load, boolean puffs) {
        double amount = Config.SMOKE_AMOUNT;
        if (amount <= 0) return;
        Random r = w.rand;
        double mean = ((puffs ? 2.5 : 0.25) + 1.5 * load) * amount;
        int n = (int) mean + (r.nextDouble() < mean - (int) mean ? 1 : 0);
        for (int i = 0; i < n; i++)
            w.spawnParticle(!puffs && load <= 0.5 ? EnumParticleTypes.SMOKE_NORMAL : EnumParticleTypes.SMOKE_LARGE,
                    at.x + 0.5 + (r.nextDouble() - 0.5) * 0.4, at.y + 1.1, at.z + 0.5 + (r.nextDouble() - 0.5) * 0.4,
                    (r.nextDouble() - 0.5) * 0.04, 0.08 + 0.1 * load, (r.nextDouble() - 0.5) * 0.04);
    }

    @Nullable
    private static Follow play(State s, String name, boolean loop, boolean fadeIn) {
        MachineType type = s.engine.type;
        SoundEvent ev = ModSounds.get(type.soundSet + "." + name);
        if (ev == null) return null;
        Follow f = new Follow(ev, s, loop, fadeIn);
        f.setPitch(type.soundPitch);
        Minecraft.getMinecraft().getSoundHandler().playSound(f);
        return f;
    }

    private static void ensureLoop(State s, String name) {
        if (name.equals(s.loopName) && s.loop != null && !s.loop.isDonePlaying()) return;
        fadeLoop(s);
        s.loop = play(s, name, true, true);
        s.loopName = name;
    }

    private static void fadeLoop(State s) {
        if (s.loop != null) s.loop.fadeOut();
        s.loop = null;
        s.loopName = "";
    }

    private static void cutOneShot(State s) {
        if (s.oneShot != null) s.oneShot.fadeOut();
        s.oneShot = null;
    }

    private static void stopAll(State s) {
        fadeLoop(s);
        cutOneShot(s);
    }
}
