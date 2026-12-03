package com.jambonbeurre78.mdg.client;

import com.jambonbeurre78.mdg.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.Vec3d;

/**
 * A machine's start sound, run loop and stop sound, following whether it works (1 s grace before stopping).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class MachineHum {
    private final String base;
    private final float volume;
    private LoopSound loop, start;
    private boolean on;
    private int idle, startTicks;

    public MachineHum(String base, float volume) {
        this.base = base;
        this.volume = volume;
    }

    public void tick(Vec3d at, boolean working) {
        SoundHandler sm = Minecraft.getMinecraft().getSoundHandler();
        idle = working ? 0 : idle + 1;
        boolean want = idle < 20;
        if (want && !on) {
            on = true;
            startTicks = 40;
            SoundEvent ev = ModSounds.get(base + "start");
            if (ev != null) sm.playSound(start = new LoopSound(ev, at, volume, false, false));
        } else if (!want && on) {
            on = false;
            if (loop != null) loop.fadeOut();
            if (start != null) start.fadeOut();
            loop = start = null;
            SoundEvent ev = ModSounds.get(base + "stop");
            if (ev != null) sm.playSound(new LoopSound(ev, at, volume, false, false));
        }
        if (!on) return;
        if (startTicks > 0) {
            startTicks--;
            return;
        }
        if (loop == null || !sm.isSoundPlaying(loop)) {
            SoundEvent ev = ModSounds.get(base + "run_loop");
            if (ev != null) sm.playSound(loop = new LoopSound(ev, at, volume, true, true));
        }
    }

    public void stop() {
        if (loop != null) loop.stopNow();
        if (start != null) start.stopNow();
        loop = start = null;
        on = false;
    }
}
