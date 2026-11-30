package com.jambonbeurre78.mdg.genset;

/** Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public enum RedstoneMode {
    IGNORED, HIGH, LOW;

    public RedstoneMode next() { return values()[(ordinal() + 1) % values().length]; }

    public static RedstoneMode byOrdinal(int i) { return i >= 0 && i < values().length ? values()[i] : HIGH; }
}
