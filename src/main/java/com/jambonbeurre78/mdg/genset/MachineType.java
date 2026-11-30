package com.jambonbeurre78.mdg.genset;

import java.util.List;

/*
 * Machine types, stats and notch tables.
 * Modified for the 1.12.2 port: ModuleDef record -> class; fuel defaults are 1.12 FluidRegistry names (1.12 has no
 * fluid tags); machines that need Create (TDI, motors) are kept for their data but never form (formable() == false).
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */

public enum MachineType {
   GENSET(
      "genset",
      MachineType.Kind.DIESEL,
      true,
      65536,
      24.0,
      0.68,
      java.util.Arrays.asList(
         new ModuleDef("radiator", 5, 6, 2),
         new ModuleDef("engine", 5, 4, 9),
         new ModuleDef("generator", 5, 4, 4),
         new ModuleDef("turbo", 5, 3, 3),
         new ModuleDef("gen_blower", 5, 2, 4),
         new ModuleDef("control_cabinet", 2, 3, 4)
      ),
      "genset",
      1.0F,
      14.0,
      10.0,
      13.43,
      11.13,
      new int[]{261, 324, 500, 612, 669, 767, 830},
      1000,
      1400
   ),
   GENSET12(
      "genset12",
      MachineType.Kind.DIESEL,
      true,
      32768,
      12.8,
      0.64,
      java.util.Arrays.asList(
         new ModuleDef("radiator12", 4, 3, 1), new ModuleDef("engine12", 4, 3, 5), new ModuleDef("generator12", 4, 3, 3)
      ),
      "genset12",
      1.0F,
      14.0,
      10.0,
      13.43,
      11.13,
      new int[]{261, 324, 500, 612, 669, 767, 830},
      1000,
      1000
   ),
   GENSET8(
      "genset8",
      MachineType.Kind.DIESEL,
      false,
      16384,
      7.2,
      0.57,
      java.util.Arrays.asList(new ModuleDef("radiator8", 3, 3, 1), new ModuleDef("engine8", 3, 3, 4), new ModuleDef("generator8", 3, 3, 2)),
      "genset8",
      1.0F,
      8.2,
      4.0,
      3.5,
      3.5,
      new int[]{698, 1128, 1541, 1800},
      2200,
      400
   ),
   GENSET6(
      "genset6",
      MachineType.Kind.DIESEL,
      false,
      8192,
      4.0,
      0.51,
      java.util.Arrays.asList(new ModuleDef("radiator6", 3, 3, 1), new ModuleDef("engine6", 3, 3, 5), new ModuleDef("generator6", 3, 3, 2)),
      "genset6",
      1.0F,
      8.2,
      4.0,
      3.5,
      3.5,
      new int[]{800, 1367, 1576, 2215},
      2500,
      200
   ),
   PETROL8(
      "petrol8",
      MachineType.Kind.PETROL,
      false,
      8192,
      0.0,
      0.35,
      java.util.Arrays.asList(
         new ModuleDef("radiator88", 3, 3, 1), new ModuleDef("engine88", 3, 3, 4), new ModuleDef("generator88", 3, 3, 2)
      ),
      "petrol8",
      1.0F,
      8.0,
      4.0,
      3.5,
      3.5,
      new int[]{680, 2350, 2900, 3350},
      4500,
      160
   ),
   TDI(
      "tdi",
      MachineType.Kind.DIESEL,
      false,
      4096,
      2.0,
      0.42,
      java.util.Arrays.asList(new ModuleDef("tdi", 3, 4, 5)),
      "tdi",
      1.0F,
      6.0,
      4.0,
      3.0,
      3.0,
      new int[]{900, 1900, 3000, 4000},
      5000,
      96
   ),
   HELI(
      "heli",
      MachineType.Kind.TURBINE,
      false,
      16384,
      0.0,
      0.3,
      java.util.Arrays.asList(new ModuleDef("heli", 3, 2, 5)),
      "heli",
      1.0F,
      24.0,
      16.0,
      2.5,
      2.5,
      new int[]{4200, 5600, 5900, 6000},
      7000,
      300
   ),
   TURBINE(
      "turbine",
      MachineType.Kind.TURBINE,
      false,
      131072,
      0.0,
      0.4,
      java.util.Arrays.asList(
         new ModuleDef("t_encl", 5, 4, 6),
         new ModuleDef("t_filter", 5, 3, 3),
         new ModuleDef("t_hrsg", 5, 4, 3),
         new ModuleDef("t_alt", 5, 4, 4)
      ),
      "turbine",
      1.0F,
      30.0,
      22.0,
      4.0,
      4.0,
      new int[]{3000, 3450, 3560, 3600},
      4000,
      5000
   ),
   MARINE6(
      "marine6",
      MachineType.Kind.MARINE,
      true,
      262144,
      0.0,
      0.75,
      java.util.Arrays.asList(
         new ModuleDef("m_frame", 5, 5, 15),
         new ModuleDef("m_scav", 3, 5, 15),
         new ModuleDef("m_cyl", 5, 7, 15),
         new ModuleDef("m_exh", 3, 7, 15),
         new ModuleDef("m_alt", 8, 7, 5)
      ),
      "genset",
      0.55F,
      14.0,
      10.0,
      13.43,
      11.13,
      new int[]{30, 40, 55, 68, 80, 92, 105},
      120,
      9000
   ),
   DIGESTER(
      "digester",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new ModuleDef("digester", 5, 6, 5)),
      "none",
      1.0F,
      1.0,
      1.0,
      1.0,
      1.0,
      new int[]{0},
      1,
      0
   ),
   COOLTOWER(
      "cooltower",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new ModuleDef("cooltower", 5, 7, 5)),
      "none",
      1.0F,
      1.0,
      1.0,
      1.0,
      1.0,
      new int[]{0},
      1,
      0
   ),
   MOTOR(
      "motor",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new ModuleDef("motor", 5, 7, 10)),
      "none",
      1.0F,
      1.0,
      1.0,
      1.0,
      1.0,
      new int[]{0},
      1,
      0
   ),
   MOTOR_M(
      "motor_m",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new ModuleDef("motor_m", 3, 4, 6)),
      "none",
      1.0F,
      1.0,
      1.0,
      1.0,
      1.0,
      new int[]{0},
      1,
      0
   );

   private static final List<String> NOTCHES_2T = java.util.Arrays.asList("idle", "n324", "n500", "n612", "n669", "n767", "n830");
   private static final double[] UPPER_2T = new double[]{0.02, 0.1, 0.25, 0.45, 0.6, 0.8, Double.MAX_VALUE};
   private static final List<String> NOTCHES_4T = java.util.Arrays.asList("idle", "run_noload", "run_half", "run_full");
   private static final double[] UPPER_4T = new double[]{0.02, 0.15, 0.65, Double.MAX_VALUE};
   private static final List<String> NOTCHES_TURBINE = java.util.Arrays.asList("idle", "low", "mid", "high");
   private static final double[] UPPER_TURBINE = new double[]{0.02, 0.35, 0.7, Double.MAX_VALUE};
   public static final double HYSTERESIS = 0.05;
   private final String id;
   public final MachineType.Kind kind;
   public final boolean twoStroke;
   public final int defaultFe;
   public final double defaultFuel;
   public final double defaultEfficiency;
   public final List<MachineType.ModuleDef> modules;
   public final String soundSet;
   public final float soundPitch;
   public final int startTicks;
   public final int shutdownTicks;
   public final int rampUpTicks;
   public final int rampDownTicks;
   public final int[] notchRpm;
   public final int rpmScale;
   public final int ratedKw;

   private MachineType(
      String id,
      MachineType.Kind kind,
      boolean twoStroke,
      int fe,
      double fuel,
      double efficiency,
      List<MachineType.ModuleDef> modules,
      String soundSet,
      float soundPitch,
      double startS,
      double shutdownS,
      double rampUpS,
      double rampDownS,
      int[] notchRpm,
      int rpmScale,
      int ratedKw
   ) {
      this.id = id;
      this.kind = kind;
      this.twoStroke = twoStroke;
      this.defaultFe = fe;
      this.defaultFuel = fuel;
      this.defaultEfficiency = efficiency;
      this.modules = modules;
      this.soundSet = soundSet;
      this.soundPitch = soundPitch;
      this.startTicks = (int)Math.round(startS * 20.0 / soundPitch);
      this.shutdownTicks = (int)Math.round(shutdownS * 20.0 / soundPitch);
      this.rampUpTicks = (int)Math.round(rampUpS * 20.0 / soundPitch);
      this.rampDownTicks = (int)Math.round(rampDownS * 20.0 / soundPitch);
      this.notchRpm = notchRpm;
      this.rpmScale = rpmScale;
      this.ratedKw = ratedKw;
   }

   public String id() {
      return this.id;
   }

   public boolean ownSounds() {
      return this.soundSet.equals(this.id);
   }

   public boolean isTurbine() {
      return this.kind == MachineType.Kind.TURBINE;
   }

   public boolean isProcess() {
      return this.kind == MachineType.Kind.PROCESS;
   }

   public boolean isMotor() {
      return this == MOTOR || this == MOTOR_M;
   }

   public boolean shaftOutput() {
      return this == TDI;
   }

   public boolean hasDriveEnd() {
      return this.isMotor() || this.shaftOutput();
   }

   public boolean fixedFuelRate() {
      return this.defaultFuel > 0.0;
   }

   public boolean modelCollision() {
      return this.kind == MachineType.Kind.MARINE;
   }

   public boolean radiatorCooled() {
      return this.kind == MachineType.Kind.DIESEL || this.kind == MachineType.Kind.PETROL;
   }

   public double fullLoadFuelRate() {
      return this.defaultFuel > 0.0 ? this.defaultFuel : this.defaultFe / (4000.0 * Math.max(0.01, this.defaultEfficiency));
   }

   public int fuelTankSize(int configured) {
      int oneMinute = (int)(Math.ceil(this.fullLoadFuelRate() * 1200.0 / 1000.0) * 1000.0);
      return Math.max(configured, oneMinute);
   }

   public int crankRpm() {
      return this.isTurbine() ? this.notchRpm[0] / 5 : (this.twoStroke ? (this.kind == MachineType.Kind.MARINE ? 12 : 90) : 180);
   }

   public int crankTicks() {
      return this.isTurbine() ? this.startTicks / 3 : (int)((this.twoStroke ? 50 : 34) / this.soundPitch);
   }

   public List<String> notches() {
      return this.isTurbine() ? NOTCHES_TURBINE : (this.twoStroke ? NOTCHES_2T : NOTCHES_4T);
   }

   public double[] notchUpperBounds() {
      return this.isTurbine() ? UPPER_TURBINE : (this.twoStroke ? UPPER_2T : UPPER_4T);
   }

   public int soundNotch(int notch) {
      return this.kind == MachineType.Kind.MARINE ? Math.min(notch, 1) : notch;
   }

   public boolean hasStarterSound() {
      return !this.twoStroke && !this.isTurbine() && this.ownSounds();
   }

   /** 1.12 fluid registry names this engine burns by default (the config can add more) */
   public List<String> defaultFuels() {
      switch (this.kind) {
         case DIESEL:
            return java.util.Arrays.asList("diesel", "biodiesel", "fuel", "refined_fuel", "boosted_diesel", "light_fuel");
         case PETROL:
            return java.util.Arrays.asList("gasoline", "petrol", "ethanol", "bioethanol", "naphtha", "lpg", "biofuel", "refined_fuel");
         case TURBINE:
            return this == HELI
               ? java.util.Arrays.asList("kerosene", "diesel", "biodiesel", "lpg", "methane", "fuel", "refined_fuel")
               : java.util.Arrays.asList("kerosene", "lpg", "methane", "ethylene", "ethene", "hydrogen", "naphtha", "diesel", "ethanol", "fuel", "refined_fuel");
         case MARINE:
            return java.util.Arrays.asList("diesel", "biodiesel", "light_fuel", "fuel");
         default:
            return java.util.Arrays.asList();
      }
   }

   public List<String> defaultHeavyFuels() {
      return this.kind == MachineType.Kind.MARINE
         ? java.util.Arrays.asList("heavy_fuel", "heavy_oil", "crude_oil", "oil", "creosote", "crude", "tree_oil")
         : java.util.Arrays.asList();
   }

   /** needs Create (a shaft drive end) in the original: not available on 1.12.2 */
   public boolean formable() {
      return !this.hasDriveEnd();
   }

   public int nextNotch(int current, double load) {
      double[] up = this.notchUpperBounds();
      int n = Math.max(0, Math.min(current, up.length - 1));

      while (n < up.length - 1 && load > up[n]) {
         n++;
      }

      while (n > 0 && load < downThreshold(up[n - 1])) {
         n--;
      }

      return n;
   }

   private static double downThreshold(double bound) {
      double d = bound - 0.05;
      return d > 0.0 ? d : bound * 0.5;
   }

   public static MachineType byId(String id) {
      for (MachineType m : values()) {
         if (m.id.equals(id)) {
            return m;
         }
      }

      return null;
   }

   public static enum Kind {
      DIESEL,
      PETROL,
      TURBINE,
      MARINE,
      PROCESS;
   }

   public static final class ModuleDef {
      private final String name;
      private final int sx, sy, sz;

      public ModuleDef(String name, int sx, int sy, int sz) {
         this.name = name;
         this.sx = sx;
         this.sy = sy;
         this.sz = sz;
      }

      public String name() { return this.name; }
      public int sx() { return this.sx; }
      public int sy() { return this.sy; }
      public int sz() { return this.sz; }

      public int cellCount() {
         return this.sx * this.sy * this.sz;
      }
   }
}
