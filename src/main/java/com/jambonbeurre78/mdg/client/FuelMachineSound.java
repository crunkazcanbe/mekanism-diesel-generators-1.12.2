package com.jambonbeurre78.mdg.client;

import com.jambonbeurre78.mdg.machines.TileFuelMachine;
import com.jambonbeurre78.mdg.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.Vec3d;

import javax.annotation.Nullable;

/** A fuel machine's sound: start, run loop, stop. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
final class FuelMachineSound {
    @Nullable
    LoopSound start, loop;
    int startTicks, idleTicks;
    boolean on;

    void tick(TileFuelMachine be) {
        SoundHandler sm = Minecraft.getMinecraft().getSoundHandler();
        Vec3d at = new Vec3d(be.getPos()).add(0.5, 1.0, 0.5);
        float vol = 0.6f;
        String base = "fuel." + be.spec().id + ".";
        idleTicks = be.working() ? 0 : idleTicks + 1;
        boolean run = idleTicks < 20;
        if (run && !on) {
            on = true;
            startTicks = 50;
            SoundEvent ev = ModSounds.get(base + "start");
            if (ev != null) {
                start = new LoopSound(ev, at, vol, false, false);
                sm.playSound(start);
            }
        } else if (!run && on) {
            on = false;
            if (loop != null) loop.fadeOut();
            if (start != null) start.fadeOut();
            loop = start = null;
            SoundEvent ev = ModSounds.get(base + "stop");
            if (ev != null) sm.playSound(new LoopSound(ev, at, vol, false, false));
        }
        if (!on) return;
        if (startTicks > 0) {
            startTicks--;
            return;
        }
        if (loop == null || !sm.isSoundPlaying(loop)) {
            SoundEvent ev = ModSounds.get(base + "run_loop");
            if (ev == null) return;
            loop = new LoopSound(ev, at, vol, true, true);
            sm.playSound(loop);
        }
    }

    void stop() {
        if (loop != null) loop.stopNow();
        if (start != null) start.stopNow();
        loop = start = null;
    }
}
