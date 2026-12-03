package com.jambonbeurre78.mdg.util;

import net.minecraft.world.World;

import java.lang.reflect.Method;

/**
 * The world's real build range. Vanilla 1.12 is y 0..255; Caves & Cliffs Backport (the pack) extends worlds to
 * y -64..319 by patching World / Chunk (24 sections per chunk: slots 0..19 for y 0..319, slots 20..23 for y -64..-1).
 * Read through CCB's own Heights API when it is there, else vanilla.
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public final class WorldHeights {
    private WorldHeights() {}

    private static final Method MIN, MAX;

    static {
        Method a = null, b = null;
        try {
            Class<?> h = Class.forName("com.exiledradio.cavesandcliffsbackport.height.Heights");
            a = h.getMethod("minY", World.class);
            b = h.getMethod("maxY", World.class);
        } catch (Throwable ignored) {
        }
        MIN = a;
        MAX = b;
    }

    private static int call(Method m, World w, int dflt) {
        if (m == null || w == null) return dflt;
        try {
            return (Integer) m.invoke(null, w);
        } catch (Throwable t) {
            return dflt;
        }
    }

    /** lowest buildable y */
    public static int minY(World w) { return call(MIN, w, 0); }

    /** highest buildable y (inclusive) */
    public static int topY(World w) { return call(MAX, w, 256) - 1; }

    public static boolean inside(World w, int y) { return y >= minY(w) && y <= topY(w); }

    /** index of y's section in a chunk's storage array (vanilla 16 slots, CCB 24 with the low sections after slot 19); -1 outside */
    public static int slot(int sections, int y) {
        int s = y >> 4;
        if (sections == 24) return s >= 0 ? (s < 20 ? s : -1) : (s >= -4 ? 24 + s : -1);
        return s >= 0 && s < sections ? s : -1;
    }
}
