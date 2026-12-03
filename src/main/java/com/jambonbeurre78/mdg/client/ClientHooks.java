package com.jambonbeurre78.mdg.client;

import com.jambonbeurre78.mdg.genset.TileGensetController;

import javax.annotation.Nullable;

/** Client-only calls from common tiles (keeps sound classes off the dedicated server). Modified for the 1.12.2 port. */
public final class ClientHooks {
    private ClientHooks() {}

    public static Object engineSound(TileGensetController be, @Nullable Object controller) {
        GensetSoundController c = controller instanceof GensetSoundController ? (GensetSoundController) controller : new GensetSoundController(be);
        c.tick();
        return c;
    }

    public static void engineSmoke(net.minecraft.world.World world, @Nullable net.minecraft.util.math.BlockPos stack, int feMax, boolean turbine, int smoke) {
        ExhaustSmoke.tick(world, stack, feMax, turbine, smoke);
    }

    public static Object fuelMachineSound(com.jambonbeurre78.mdg.machines.TileFuelMachine be, @Nullable Object state) {
        FuelMachineSound s = state instanceof FuelMachineSound ? (FuelMachineSound) state : new FuelMachineSound();
        s.tick(be);
        return s;
    }

    public static void stopFuelMachineSound(@Nullable Object state) {
        if (state instanceof FuelMachineSound) ((FuelMachineSound) state).stop();
    }

    /** the portable genset: the petrol V8's no-load loop, pitched up */
    public static Object portableSound(net.minecraft.tileentity.TileEntity be, boolean running, @Nullable Object state) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        LoopSound s = state instanceof LoopSound ? (LoopSound) state : null;
        if (running) {
            if (s == null || !mc.getSoundHandler().isSoundPlaying(s)) {
                net.minecraft.util.SoundEvent ev = com.jambonbeurre78.mdg.registry.ModSounds.get("petrol8.run_noload_loop");
                if (ev == null) return null;
                s = new LoopSound(ev, new net.minecraft.util.math.Vec3d(be.getPos()).add(0.5, 0.5, 0.5), 0.8f, true, true);
                s.setPitch(1.5f);
                mc.getSoundHandler().playSound(s);
            }
            return s;
        }
        if (s != null) s.fadeOut();
        return null;
    }

    public static void stopPortableSound(@Nullable Object state) {
        if (state instanceof LoopSound) ((LoopSound) state).stopNow();
    }

    /** a refinery unit's start / run loop / stop (upstream MachineHum) */
    public static Object machineHum(net.minecraft.tileentity.TileEntity be, @Nullable Object state, String base, boolean working) {
        MachineHum h = state instanceof MachineHum ? (MachineHum) state : new MachineHum(base, 0.7f);
        h.tick(new net.minecraft.util.math.Vec3d(be.getPos()).add(0.5, 1.5, 0.5), working);
        return h;
    }

    public static void stopHum(@Nullable Object state) {
        if (state instanceof MachineHum) ((MachineHum) state).stop();
    }

    public static void stopEngineSound(@Nullable Object controller) {
        if (controller instanceof GensetSoundController) ((GensetSoundController) controller).stopAll();
    }
}
