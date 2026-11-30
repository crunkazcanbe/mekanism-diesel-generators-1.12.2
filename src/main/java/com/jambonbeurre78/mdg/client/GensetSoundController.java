package com.jambonbeurre78.mdg.client;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.TileGensetController;
import com.jambonbeurre78.mdg.genset.TileGensetController.EngineState;
import com.jambonbeurre78.mdg.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import javax.annotation.Nullable;

/**
 * The engine's sound: start (with the starter), a loop per throttle notch, ramp-up / ramp-down between idle and load,
 * shutdown; a quieter copy of the loop at the exhaust stack; silencers lower both.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class GensetSoundController {
    private static final float[] ENGINE_GAIN = {1.0f, 0.6f, 0.5f}, STACK_GAIN = {1.0f, 0.25f, 0.12f};
    private final TileGensetController be;
    private final MachineType type;
    private EngineState lastState;
    private int lastNotch = -1;
    @Nullable
    private LoopSound loop, stackLoop, oneShot, starter;
    private String loopName = "";
    private int loopDelay;

    public GensetSoundController(TileGensetController be) {
        this.be = be;
        this.type = be.type();
    }

    private int silence() { return Math.min(2, be.silencers()); }

    private void applyGain() {
        for (LoopSound s : new LoopSound[]{loop, oneShot, starter}) if (s != null) s.setGain(ENGINE_GAIN[silence()]);
        if (stackLoop != null) stackLoop.setGain(STACK_GAIN[silence()]);
    }

    private static void play(LoopSound s) { Minecraft.getMinecraft().getSoundHandler().playSound(s); }

    private static boolean active(@Nullable LoopSound s) { return s != null && Minecraft.getMinecraft().getSoundHandler().isSoundPlaying(s); }

    @Nullable
    private LoopSound oneShot(String name) {
        SoundEvent ev = ModSounds.get(type.soundSet + "." + name);
        if (ev == null) return null;
        LoopSound s = new LoopSound(ev, be.engineCenter(), 1f, false, false);
        s.setPitch(type.soundPitch);
        s.setGainNow(ENGINE_GAIN[silence()]);
        play(s);
        return s;
    }

    public void tick() {
        applyGain();
        EngineState state = be.engineState();
        int notch = type.soundNotch(be.notch());
        boolean firstTick = lastState == null;
        if (state != lastState) {
            switch (state) {
                case CRANKING:
                    stopLoops();
                    if (firstTick && be.stateTicks() >= 10) break;     // joined while it was already cranking
                    cutOneShot();
                    oneShot = oneShot("start");
                    if (type.hasStarterSound() && Config.STARTER_SOUND) starter = oneShot("starter");
                    break;
                case STARTING:
                    if (starter != null) {
                        starter.fadeOut();
                        starter = null;
                    }
                    break;
                case IDLE:
                case RUNNING:
                    if (lastState == EngineState.STARTING || lastState == EngineState.CRANKING) loopDelay = 0;
                    break;
                case STOPPING:
                    stopLoops();
                    cutOneShot();
                    if (!firstTick || be.stateTicks() < 10) oneShot = oneShot("shutdown");
                    break;
                case OFF:
                    stopLoops();
                    if (starter != null) {
                        starter.fadeOut();
                        starter = null;
                    }
                    break;
            }
            lastState = state;
        }
        if (state != EngineState.IDLE && state != EngineState.RUNNING) {
            lastNotch = 0;
            return;
        }
        if (lastNotch >= 0 && notch != lastNotch) {
            if (lastNotch == 0 && notch > 0) {
                cutOneShot();
                oneShot = oneShot("rampup");
                loopDelay = Math.max(0, type.rampUpTicks - 10);
                fadeLoops();
            } else if (lastNotch > 0 && notch == 0) {
                cutOneShot();
                oneShot = oneShot("rampdown");
                loopDelay = Math.max(0, type.rampDownTicks - 10);
                fadeLoops();
            }
        }
        if (loopDelay > 0) loopDelay--;
        else ensureLoop(type.notches().get(Math.min(notch, type.notches().size() - 1)));
        lastNotch = notch;
    }

    private void ensureLoop(String notchName) {
        String name = notchName + "_loop";
        if (name.equals(loopName) && active(loop)) return;
        fadeLoops();
        SoundEvent ev = ModSounds.get(type.soundSet + "." + name);
        if (ev == null) return;
        loopName = name;
        loop = new LoopSound(ev, be.engineCenter(), 1f, true, true);
        loop.setPitch(type.soundPitch);
        loop.setGainNow(ENGINE_GAIN[silence()]);
        play(loop);
        BlockPos stack = be.stackPos();
        if (stack != null && Config.STACK_SOUND) {
            stackLoop = new LoopSound(ev, new Vec3d(stack).add(0.5, 0.5, 0.5), 0.6f, true, true);
            stackLoop.setPitch(type.soundPitch);
            stackLoop.setGainNow(STACK_GAIN[silence()]);
            play(stackLoop);
        }
    }

    private void fadeLoops() {
        if (loop != null) loop.fadeOut();
        if (stackLoop != null) stackLoop.fadeOut();
        loop = stackLoop = null;
        loopName = "";
    }

    private void stopLoops() {
        fadeLoops();
        loopDelay = 0;
    }

    private void cutOneShot() {
        if (oneShot != null) oneShot.fadeOut();
        oneShot = null;
    }

    public void stopAll() {
        for (LoopSound s : new LoopSound[]{loop, stackLoop, oneShot, starter}) if (s != null) Minecraft.getMinecraft().getSoundHandler().stopSound(s);
        loop = stackLoop = oneShot = starter = null;
        loopName = "";
    }
}
