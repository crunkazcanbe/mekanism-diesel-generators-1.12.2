package com.jambonbeurre78.mdg.client;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.item.EarDefendersItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.Vec3d;

/**
 * An engine sound at a fixed spot that fades in / out and follows a gain (silencers), muffled by ear defenders.
 * Modified for the 1.12.2 port (MovingSound); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class LoopSound extends MovingSound {
    private final float maxVolume, step = 0.1f;
    private float level, target = 1, gain = 1, gainTarget = 1;
    /** 1.12 sets the hearing range from the first volume read (16 blocks x volume above 1): report 2 once = 32 blocks */
    private boolean rangeRead;

    public LoopSound(SoundEvent event, Vec3d pos, float maxVolume, boolean loop, boolean fadeIn) {
        super(event, SoundCategory.BLOCKS);
        this.xPosF = (float) pos.x;
        this.yPosF = (float) pos.y;
        this.zPosF = (float) pos.z;
        this.repeat = loop;
        this.repeatDelay = 0;
        this.attenuationType = ISound.AttenuationType.LINEAR;
        this.maxVolume = maxVolume;
        this.level = fadeIn ? 0 : 1;
        this.volume = Math.max(0.001f, this.level * maxVolume * muffle());
    }

    private static float muffle() {
        return (float) Config.SOUND_VOLUME * (EarDefendersItem.worn(Minecraft.getMinecraft().player) ? EarDefendersItem.MUFFLE : 1f);
    }

    @Override
    public float getVolume() {
        if (!rangeRead) {
            rangeRead = true;
            return 2.0f;
        }
        return super.getVolume();
    }

    public void setPitch(float pitch) { this.pitch = pitch; }

    public void fadeOut() { this.target = 0; }

    public void setGain(float g) { this.gainTarget = g; }

    public void setGainNow(float g) {
        this.gain = this.gainTarget = g;
        this.volume = Math.max(0.001f, this.level * this.maxVolume * this.gain * muffle());
    }

    public boolean fadingOut() { return this.target == 0; }

    public void stopNow() { this.donePlaying = true; }

    @Override
    public void update() {
        if (level < target) level = Math.min(target, level + step);
        else if (level > target) level = Math.max(target, level - step);
        gain += (gainTarget - gain) * 0.1f;
        this.volume = Math.max(0.001f, level * maxVolume * gain * muffle());
        if (target == 0 && level <= 0) this.donePlaying = true;
    }
}
