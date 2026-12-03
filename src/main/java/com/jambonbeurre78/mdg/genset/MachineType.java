package com.jambonbeurre78.mdg.genset;

import java.util.List;

/*
 * Machine types, stats and notch tables.
 * Updated to upstream 1.5.0 (74 machines: W50, refinery units, offshore machines, MOTOR_XL, PETROLUNIT).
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
         new MachineType.ModuleDef("radiator", 5, 6, 2),
         new MachineType.ModuleDef("engine", 5, 4, 9),
         new MachineType.ModuleDef("generator", 5, 4, 4),
         new MachineType.ModuleDef("turbo", 5, 3, 3),
         new MachineType.ModuleDef("gen_blower", 5, 2, 4),
         new MachineType.ModuleDef("control_cabinet", 2, 3, 4)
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
         new MachineType.ModuleDef("radiator12", 4, 3, 1), new MachineType.ModuleDef("engine12", 4, 3, 5), new MachineType.ModuleDef("generator12", 4, 3, 3)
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
      java.util.Arrays.asList(new MachineType.ModuleDef("radiator8", 3, 3, 1), new MachineType.ModuleDef("engine8", 3, 3, 4), new MachineType.ModuleDef("generator8", 3, 3, 2)),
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
      java.util.Arrays.asList(new MachineType.ModuleDef("radiator6", 3, 3, 1), new MachineType.ModuleDef("engine6", 3, 3, 5), new MachineType.ModuleDef("generator6", 3, 3, 2)),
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
         new MachineType.ModuleDef("radiator88", 3, 3, 1), new MachineType.ModuleDef("engine88", 3, 3, 4), new MachineType.ModuleDef("generator88", 3, 3, 2)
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
      java.util.Arrays.asList(new MachineType.ModuleDef("tdi", 3, 4, 5)),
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
   PETROLUNIT(
      "petrolunit",
      MachineType.Kind.PETROL,
      false,
      1280,
      0.0,
      0.28,
      java.util.Arrays.asList(new MachineType.ModuleDef("petrolunit", 3, 2, 3)),
      "petrol8",
      1.3F,
      8.0,
      4.0,
      3.5,
      3.5,
      new int[]{900, 2400, 3000, 3600},
      4500,
      25
   ),
   HELI(
      "heli",
      MachineType.Kind.TURBINE,
      false,
      16384,
      0.0,
      0.3,
      java.util.Arrays.asList(new MachineType.ModuleDef("heli", 3, 2, 5)),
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
         new MachineType.ModuleDef("t_encl", 5, 4, 6),
         new MachineType.ModuleDef("t_filter", 5, 3, 3),
         new MachineType.ModuleDef("t_hrsg", 5, 4, 3),
         new MachineType.ModuleDef("t_alt", 5, 4, 4)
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
         new MachineType.ModuleDef("m_frame", 5, 5, 15),
         new MachineType.ModuleDef("m_scav", 3, 5, 15),
         new MachineType.ModuleDef("m_cyl", 5, 7, 15),
         new MachineType.ModuleDef("m_exh", 3, 7, 15),
         new MachineType.ModuleDef("m_alt", 8, 7, 5)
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
   W50(
      "w50",
      MachineType.Kind.MARINE,
      true,
      524288,
      0.0,
      0.49,
      java.util.Arrays.asList(new MachineType.ModuleDef("w50", 6, 7, 22)),
      "genset",
      0.7F,
      14.0,
      10.0,
      13.43,
      11.13,
      new int[]{300, 350, 400, 440, 470, 495, 514},
      600,
      17100
   ),
   DIGESTER(
      "digester",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("digester", 5, 6, 5)),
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
      java.util.Arrays.asList(new MachineType.ModuleDef("cooltower", 5, 7, 5)),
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
      java.util.Arrays.asList(new MachineType.ModuleDef("motor", 5, 7, 10)),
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
      java.util.Arrays.asList(new MachineType.ModuleDef("motor_m", 3, 4, 6)),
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
   MOTOR_XL(
      "motor_xl",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("motor_xl", 7, 8, 10)),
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
   SEPARATOR(
      "separator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("separator", 3, 3, 3)),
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
   RADIATOR(
      "radiator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("radiator", 3, 2, 3)),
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
   FURNACE(
      "furnace",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("furnace", 5, 14, 5)),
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
   COLUMN(
      "column",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("column", 5, 24, 5)),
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
   VACUUM_COLUMN(
      "vacuum_column",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("vacuum_column", 5, 22, 5)),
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
   VACUUM_PUMP(
      "vacuum_pump",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("vacuum_pump", 3, 3, 3)),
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
   FLARE(
      "flare",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("flare", 3, 24, 3)),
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
   COKER(
      "coker",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("coker", 7, 17, 5)),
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
   HYDROTREATER(
      "hydrotreater",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("hydrotreater", 5, 14, 3)),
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
   REFORMER(
      "reformer",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("reformer", 7, 12, 3)),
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
   RECYCLE_COMPRESSOR(
      "recycle_compressor",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("recycle_compressor", 5, 5, 5)),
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
   CLAUS(
      "claus",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("claus", 6, 5, 3)),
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
   STORAGE_TANK(
      "storage_tank",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("storage_tank", 7, 5, 7)),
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
   BLENDING(
      "blending",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("blending", 5, 4, 3)),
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
   FCC(
      "fcc",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("fcc", 8, 20, 5)),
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
   LUBE_SEPARATOR(
      "lube_separator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("lube_separator", 3, 3, 3)),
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
   FUEL_PURIFIER(
      "fuel_purifier",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("fuel_purifier", 5, 3, 3)),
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
   FUEL_BOOSTER(
      "fuel_booster",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("fuel_booster", 5, 3, 3)),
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
   OFS_TOPDRIVE(
      "ofs_topdrive",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_topdrive", 3, 6, 3)),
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
   OFS_DRAWWORKS(
      "ofs_drawworks",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_drawworks", 8, 3, 4)),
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
   OFS_MUD_PUMP(
      "ofs_mud_pump",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_mud_pump", 3, 3, 7)),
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
   OFS_MUD_SYSTEM(
      "ofs_mud_system",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_mud_system", 12, 4, 4)),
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
   OFS_BOP(
      "ofs_bop",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_bop", 3, 6, 3)),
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
   OFS_ACCUMULATOR(
      "ofs_accumulator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_accumulator", 5, 3, 3)),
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
   OFS_XMAS_TREE(
      "ofs_xmas_tree",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_xmas_tree", 1, 3, 1)),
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
   OFS_MANIFOLD(
      "ofs_manifold",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_manifold", 6, 3, 3)),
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
   OFS_HP_SEPARATOR(
      "ofs_hp_separator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_hp_separator", 9, 4, 3)),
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
   OFS_LP_SEPARATOR(
      "ofs_lp_separator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_lp_separator", 9, 4, 3)),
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
   OFS_TEST_SEPARATOR(
      "ofs_test_separator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_test_separator", 6, 4, 3)),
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
   OFS_CENTRIFUGE(
      "ofs_centrifuge",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_centrifuge", 3, 6, 3)),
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
   OFS_METERING(
      "ofs_metering",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_metering", 6, 2, 3)),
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
   OFS_PIG_LAUNCHER(
      "ofs_pig_launcher",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_pig_launcher", 8, 2, 2)),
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
   OFS_COMPRESSOR_TRAIN(
      "ofs_compressor_train",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_compressor_train", 16, 5, 4)),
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
   OFS_GLYCOL(
      "ofs_glycol",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_glycol", 8, 10, 3)),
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
   OFS_KO_DRUM(
      "ofs_ko_drum",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_ko_drum", 3, 6, 3)),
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
   OFS_LIFT_PUMP(
      "ofs_lift_pump",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_lift_pump", 3, 28, 3)),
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
   OFS_DEAERATOR(
      "ofs_deaerator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_deaerator", 6, 9, 3)),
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
   OFS_INJECTION_PUMP(
      "ofs_injection_pump",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_injection_pump", 3, 5, 10)),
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
   OFS_HYDROCYCLONES(
      "ofs_hydrocyclones",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_hydrocyclones", 5, 3, 3)),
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
   OFS_FRESH_WATER(
      "ofs_fresh_water",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("ofs_fresh_water", 9, 3, 3)),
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
   AMINE_UNIT(
      "amine_unit",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("amine_unit", 11, 22, 5, 929)),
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
   SOUR_WATER_STRIPPER(
      "sour_water_stripper",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("sour_water_stripper", 3, 16, 3, 140)),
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
   GAS_PLANT(
      "gas_plant",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("gas_plant", 11, 32, 5, 1295)),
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
   HYDROGEN_PLANT(
      "hydrogen_plant",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("hydrogen_plant", 9, 12, 11, 577)),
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
   ISOMERISATION(
      "isomerisation",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("isomerisation", 11, 26, 5, 763)),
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
   SULFUR_GRANULATOR(
      "sulfur_granulator",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("sulfur_granulator", 5, 18, 5, 209)),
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
   STEAM_PLANT(
      "steam_plant",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("steam_plant", 15, 14, 13, 1069)),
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
   LOADING_ARM(
      "loading_arm",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("loading_arm", 3, 7, 6, 26)),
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
   WASTE_WATER_TREATMENT(
      "waste_water_treatment",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("waste_water_treatment", 9, 6, 9, 236)),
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
   HYDROCRACKER(
      "hydrocracker",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("hydrocracker", 13, 28, 5, 930)),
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
   ALKYLATION(
      "alkylation",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("alkylation", 11, 16, 5, 427)),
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
   KEROSENE_HYDROTREATER(
      "kerosene_hydrotreater",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("kerosene_hydrotreater", 9, 14, 5, 272)),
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
   TAIL_GAS_UNIT(
      "tail_gas_unit",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("tail_gas_unit", 11, 16, 5, 434)),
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
   STEAM_BOILER(
      "steam_boiler",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("steam_boiler", 11, 22, 11, 1687)),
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
   STEAM_TURBINE(
      "steam_turbine",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("steam_turbine", 24, 6, 5, 562)),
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
   STEAM_CONDENSER(
      "steam_condenser",
      MachineType.Kind.PROCESS,
      false,
      0,
      0.0,
      0.0,
      java.util.Arrays.asList(new MachineType.ModuleDef("steam_condenser", 14, 7, 7, 568)),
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
      return this == MOTOR || this == MOTOR_M || this == MOTOR_XL;
   }

   public boolean shaftOutput() {
      return this == TDI || this == PETROLUNIT;
   }

   /** driven by a Create shaft (or, on 1.12.2 without Create, by FE through the energy port: see RefineryUnit) */
   public boolean shaftInput() {
      if (this == SEPARATOR) return true;
      com.jambonbeurre78.mdg.process.RefineryUnit u = com.jambonbeurre78.mdg.process.RefineryUnit.of(this);
      return u != null && u.shaft();
   }

   public boolean refineryUnit() {
      return com.jambonbeurre78.mdg.process.RefineryUnit.of(this) != null;
   }

   public net.minecraft.util.EnumFacing driveSide() {
      if (this.shaftOutput() || this.isMotor()) return net.minecraft.util.EnumFacing.NORTH;          // the output shaft leaves the front ('K' cell, z = 0)
      com.jambonbeurre78.mdg.process.RefineryUnit u = com.jambonbeurre78.mdg.process.RefineryUnit.of(this);
      return u != null && u.driveSide() != null ? u.driveSide() : net.minecraft.util.EnumFacing.DOWN;
   }

   @javax.annotation.Nullable
   public String refinerySound() {
      switch (this) {
         case SEPARATOR: case LUBE_SEPARATOR: case FUEL_PURIFIER: case OFS_MUD_SYSTEM: case OFS_CENTRIFUGE: return "centrifuge";
         case RADIATOR: case CLAUS: case FCC: case WASTE_WATER_TREATMENT: return "fan";
         case FURNACE: case HYDROGEN_PLANT: case STEAM_PLANT: case STEAM_BOILER: return "burner";
         case COLUMN: case VACUUM_COLUMN: case HYDROTREATER: case REFORMER: case AMINE_UNIT: case SOUR_WATER_STRIPPER: case GAS_PLANT: case ISOMERISATION:
         case HYDROCRACKER: case ALKYLATION: case KEROSENE_HYDROTREATER: case TAIL_GAS_UNIT: return "process";
         case VACUUM_PUMP: case RECYCLE_COMPRESSOR: case OFS_DEAERATOR: case STEAM_TURBINE: return "compressor";
         case FLARE: return "flare";
         case COKER: case BLENDING: case OFS_TOPDRIVE: case OFS_DRAWWORKS: case SULFUR_GRANULATOR: return "drill";
         case FUEL_BOOSTER: case OFS_MUD_PUMP: case OFS_ACCUMULATOR: case OFS_LIFT_PUMP: case OFS_INJECTION_PUMP: case OFS_FRESH_WATER: case LOADING_ARM:
         case STEAM_CONDENSER: return "pump";
         default: return null;
      }
   }

   public boolean airStart() {
      return this == W50 || this == MARINE6;
   }

   public boolean dualFuel() {
      return this == W50;
   }

   public boolean oilLoop() {
      return this == W50 || this == MARINE6;
   }

   public boolean hasDriveEnd() {
      return this.isMotor() || this.shaftOutput() || this.shaftInput();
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
      return this.isTurbine() ? this.notchRpm[0] / 5 : (this.twoStroke ? (this == MARINE6 ? 12 : 90) : 180);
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
      return this == MARINE6 ? Math.min(notch, 1) : notch;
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

   /**
    * 1.12.2 port: machines whose logic is ported so far (the rest keep their data and blocks but do not form yet).
    * Machines with a Create drive end form only when Create is loaded, except refinery units, which also run on FE.
    */
   public boolean formable() {
      if (!PORTED.contains(this)) return false;
      if (this.refineryUnit() || this == SEPARATOR || this.shaftOutput()) return true;      // petrol units: FE out of the K cell without Create
      return !this.hasDriveEnd() || net.minecraftforge.fml.common.Loader.isModLoaded("create");
   }

   private static final java.util.Set<MachineType> PORTED = java.util.EnumSet.of(
      GENSET, GENSET12, GENSET8, GENSET6, PETROL8, TDI, PETROLUNIT, MOTOR, MOTOR_M, MOTOR_XL, HELI, TURBINE, MARINE6, W50, DIGESTER, COOLTOWER,
      SEPARATOR, RADIATOR, FURNACE, COLUMN, VACUUM_COLUMN, VACUUM_PUMP, FLARE, COKER, HYDROTREATER, REFORMER, RECYCLE_COMPRESSOR, CLAUS,
      STORAGE_TANK, BLENDING, FCC, LUBE_SEPARATOR, FUEL_PURIFIER, FUEL_BOOSTER, AMINE_UNIT, SOUR_WATER_STRIPPER, GAS_PLANT, HYDROGEN_PLANT,
      ISOMERISATION, SULFUR_GRANULATOR, STEAM_PLANT, LOADING_ARM, WASTE_WATER_TREATMENT, HYDROCRACKER, ALKYLATION, KEROSENE_HYDROTREATER,
      TAIL_GAS_UNIT, STEAM_BOILER, STEAM_TURBINE, STEAM_CONDENSER,
      OFS_TOPDRIVE, OFS_DRAWWORKS, OFS_MUD_PUMP, OFS_MUD_SYSTEM, OFS_BOP, OFS_ACCUMULATOR, OFS_XMAS_TREE, OFS_MANIFOLD, OFS_HP_SEPARATOR,
      OFS_LP_SEPARATOR, OFS_TEST_SEPARATOR, OFS_CENTRIFUGE, OFS_METERING, OFS_PIG_LAUNCHER, OFS_COMPRESSOR_TRAIN, OFS_GLYCOL, OFS_KO_DRUM,
      OFS_LIFT_PUMP, OFS_DEAERATOR, OFS_INJECTION_PUMP, OFS_HYDROCYCLONES, OFS_FRESH_WATER);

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

      private final int cells;

      public ModuleDef(String name, int sx, int sy, int sz) {
         this(name, sx, sy, sz, 0);
      }

      /** cells: a sparse module's real cell count (0 = the whole box) */
      public ModuleDef(String name, int sx, int sy, int sz, int cells) {
         this.name = name;
         this.sx = sx;
         this.sy = sy;
         this.sz = sz;
         this.cells = cells;
      }

      public int cells() { return this.cells; }

      public String name() { return this.name; }
      public int sx() { return this.sx; }
      public int sy() { return this.sy; }
      public int sz() { return this.sz; }

      public int cellCount() {
         return this.cells > 0 ? this.cells : this.sx * this.sy * this.sz;
      }
   }
}
