package com.jambonbeurre78.mdg.genset;

import javax.annotation.Nullable;

/**
 * Controller blocks by machine category (upstream 1.5.0): a layout may ask for a category controller ('1'..'6'); the
 * generic control panel 'P' is accepted there too.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public enum ControllerCategory {
    POWER('1', "power"), PROCESS('2', "process"), STORAGE('3', "storage"), UTILITIES('4', "utilities"), OFFSHORE('5', "offshore"), MOTOR('6', "motor");

    public static final char GENERIC = 'P';
    public final char symbol;
    public final String id;

    ControllerCategory(char symbol, String id) {
        this.symbol = symbol;
        this.id = id;
    }

    public String blockId() { return "controller_" + this.id; }

    @Nullable
    public static ControllerCategory bySymbol(char symbol) {
        for (ControllerCategory c : values()) if (c.symbol == symbol) return c;
        return null;
    }

    public static boolean isController(char symbol) { return symbol == GENERIC || bySymbol(symbol) != null; }

    public static boolean accepts(char wanted, char placed) { return wanted == placed || placed == GENERIC && bySymbol(wanted) != null; }
}
