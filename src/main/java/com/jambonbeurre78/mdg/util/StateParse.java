package com.jambonbeurre78.mdg.util;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "namespace:block[prop=value,...]" (1.21 block state strings in the original's templates and structures) -> a 1.12
 * state. Blocks that 1.12 does not have (Create Deco, 1.13+ vanilla) map to the nearest thing we have; unknown
 * properties are ignored; anything unknown becomes air (logged once).
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public final class StateParse {
    private StateParse() {}

    private static final Map<String, String> REMAP = new HashMap<>();
    private static final Map<String, IBlockState> CACHE = new ConcurrentHashMap<>();

    static {
        // Create Deco is not on 1.12: industrial iron -> vanilla iron / our offshore steel
        REMAP.put("createdeco:industrial_iron_bars", "minecraft:iron_bars");
        REMAP.put("createdeco:industrial_iron_catwalk", "minecraft:iron_trapdoor[half=bottom]");
        REMAP.put("createdeco:industrial_iron_sheet_metal", "mekanismdieselgenerators:offshore_steel_block");
        REMAP.put("createdeco:zinc_sheet_metal", "minecraft:concrete[color=silver]");
        // 1.13+ vanilla names
        REMAP.put("minecraft:polished_andesite", "minecraft:stone[variant=smooth_andesite]");
        REMAP.put("minecraft:smooth_stone", "minecraft:stone[variant=stone]");
        REMAP.put("minecraft:stone_bricks", "minecraft:stonebrick");
        REMAP.put("minecraft:cave_air", "minecraft:air");
        REMAP.put("minecraft:void_air", "minecraft:air");
        REMAP.put("minecraft:water", "minecraft:water");
        // the refinery site / offshore platform templates (upstream 1.5.0, saved on 1.21 with Create, Create Deco, Chipped...)
        String[][] m = {
            // catwalk railing: see special() (an open iron trapdoor standing on the railing's edge)
            {"createdeco:industrial_iron_catwalk_stairs", "minecraft:stone_brick_stairs"},
            {"createdeco:industrial_iron_ladder", "create:andesite_ladder|minecraft:ladder"},
            {"createdeco:industrial_iron_mesh_fence", "minecraft:iron_bars"},
            {"createdeco:industrial_iron_support", "create:metal_girder[axis=y]|minecraft:iron_bars"},
            {"createdeco:industrial_iron_trapdoor", "minecraft:iron_trapdoor"},
            {"createdeco:industrial_iron_window", "create:industrial_iron_window_pane|minecraft:stained_glass_pane[color=gray]"},
            {"createdeco:andesite_sheet_metal", "minecraft:stone[variant=smooth_andesite]"},
            {"createdeco:iron_sheet_metal", "minecraft:iron_block"},
            {"create:calcite_pillar", "minecraft:quartz_block[variant=lines_y]"},
            {"create:granite_pillar", "minecraft:stone[variant=smooth_granite]"},
            {"create:cut_diorite_bricks", "minecraft:stone[variant=smooth_diorite]"},
            {"create:cut_granite_bricks", "minecraft:stone[variant=smooth_granite]"},
            {"create:layered_calcite", "minecraft:quartz_block"},
            {"create:layered_granite", "minecraft:stone[variant=granite]"},
            {"create:polished_cut_granite", "minecraft:stone[variant=smooth_granite]"},
            {"create:industrial_iron_block", "create:industrial_iron_block|minecraft:iron_block"},
            {"create:weathered_iron_block", "create:weathered_iron_block|minecraft:iron_block"},
            {"create:weathered_iron_window", "create:window_iron[variant=industrial_rusty]|minecraft:stained_glass[color=gray]"},
            {"create:framed_glass_pane", "create:framed_glass_pane|minecraft:glass_pane"},
            {"create:metal_girder", "create:metal_girder|minecraft:iron_bars"},
            {"create:andesite_casing", "create:casing[variant=andesite]|minecraft:stone[variant=smooth_andesite]"},
            {"create:brass_casing", "create:casing[variant=brass]|minecraft:stained_hardened_clay[color=yellow]"},
            {"create:polished_cut_calcite", "minecraft:quartz_block"},
            {"create:fluid_tank", "create:fluid_tank|minecraft:iron_block"},      // Create Legacy+ tanks stack in columns by themselves (a wide tank: columns side by side); the site's pipes join them
            // tracks: see special() (vanilla rail along the track)
            {"twigs:smooth_stone_bricks", "minecraft:stonebrick"},
            {"minecraft:stone_brick_slab", "minecraft:stone_slab[variant=stone_brick]"},
            {"chipped:bordered_bricks", "minecraft:brick_block"},
            {"chipped:light_gray_concrete_bricks", "minecraft:concrete[color=silver]"},
            {"chipped:light_gray_concrete_tiles", "minecraft:concrete[color=silver]"},
            {"chipped:sanded_andesite", "minecraft:stone[variant=smooth_andesite]"},
            {"chipped:sanded_deepslate", "minecraft:concrete[color=gray]"},
            {"chipped:smooth_stone_mini_tiles", "minecraft:stone"},
            {"diagonalwindows:chipped/large_diamond_leaded_glass_pane", "create:framed_glass_pane|minecraft:glass_pane"},
            {"framedblocks:framed_panel", "minecraft:quartz_block"},      // building cladding (upstream's own fallback: polished cut calcite)
            {"ae2:cable_bus", "minecraft:stone[variant=smooth_andesite]"},      // facaded cables set in the yard floor: the floor they show
            {"mekanism:bounding_block", "minecraft:air"},      // collision cells of the Mekanism generators below: their main block draws the whole model
            {"mekanism:ultimate_energy_cube", "mekanism:energycube|minecraft:iron_block"},
            {"mekanism:ultimate_mechanical_pipe", "mekanismdieselgenerators:small_steel_fluid_pipe"},
            {"mekanismgenerators:advanced_solar_generator", "mekanismgenerators:generator[type=advanced_solar_generator]|minecraft:daylight_detector"},
            {"mekmm:large_wind_generator", "mekanismgenerators:generator[type=wind_generator]|minecraft:iron_bars"},
            {"mekanismdieselgenerators:tank_valve", "minecraft:iron_block"},      // upstream's tank valve (not ported): a tank wall cell
            {"minecraft:black_concrete", "minecraft:concrete[color=black]"}, {"minecraft:green_concrete", "minecraft:concrete[color=green]"},
            {"minecraft:orange_concrete", "minecraft:concrete[color=orange]"}, {"minecraft:red_concrete", "minecraft:concrete[color=red]"},
            {"minecraft:white_concrete", "minecraft:concrete[color=white]"}, {"minecraft:yellow_concrete", "minecraft:concrete[color=yellow]"},
            {"minecraft:light_gray_concrete", "minecraft:concrete[color=silver]"}, {"minecraft:gray_concrete", "minecraft:concrete[color=gray]"},
            {"minecraft:coarse_dirt", "minecraft:dirt[variant=coarse_dirt]"},
            {"minecraft:deepslate_tile_slab", "minecraft:stone_slab[variant=stone_brick]"},
            {"minecraft:deepslate_tiles", "minecraft:stonebrick"},
            {"minecraft:dirt_path", "minecraft:grass_path"}, {"minecraft:grass_block", "minecraft:grass"},
            {"minecraft:lantern", "minecraft:torch"}, {"minecraft:light", "mekanismdieselgenerators:light_source"},
            {"minecraft:oak_leaves", "minecraft:leaves[variant=oak,decayable=false]"}, {"minecraft:oak_log", "minecraft:log[variant=oak]"},
            {"minecraft:polished_andesite_slab", "minecraft:stone_slab[variant=stone]"},
            {"minecraft:polished_blackstone_slab", "minecraft:stone_slab[variant=nether_brick]"},
            {"minecraft:smooth_quartz_slab", "minecraft:stone_slab[variant=quartz]"},
            {"minecraft:smooth_stone_slab", "minecraft:stone_slab[variant=stone]"},
            {"minecraft:polished_granite", "minecraft:stone[variant=smooth_granite]"},
            {"minecraft:red_terracotta", "minecraft:stained_hardened_clay[color=red]"},
            {"minecraft:verdant_froglight", "minecraft:sea_lantern"},
        };
        for (String[] e : m) REMAP.put(e[0], e[1]);
    }

    /** 1.21 property values that 1.12 spells differently (slab "type" -> "half") */
    private static String fixProp(String name, String value) {
        if (name.equals("type") && (value.equals("top") || value.equals("bottom"))) return "half=" + value;
        if (name.equals("axis") && value.equals("y")) return "axis=y";
        return name + "=" + value;
    }

    /**
     * 1.21 blocks whose 1.12 stand-in depends on their properties: Create Deco catwalk railings (rails on the sides marked
     * true) -> an open iron trapdoor against the first such side; Create tracks -> vanilla rail along the track.
     */
    static String special(String id, String props) {
        if (id.equals("createdeco:industrial_iron_catwalk_railing")) {
            // an open 1.12 trapdoor lies against the side opposite its facing
            for (String[] d : new String[][]{{"north", "south"}, {"south", "north"}, {"east", "west"}, {"west", "east"}})
                if (props.contains(d[0] + "=true")) return "minecraft:iron_trapdoor[open=true,half=bottom,facing=" + d[1] + "]";
            return "minecraft:air";
        }
        if (id.equals("create:track") || id.equals("create:track_station"))
            return "minecraft:rail[shape=" + (props.contains("shape=zo") ? "north_south" : "east_west") + "]";
        return null;
    }

    /** add or override a mapping, e.g. a 1.21 block id -> "modid:block[prop=value]" */
    public static void remap(String from, String to) {
        REMAP.put(from, to);
        CACHE.clear();
    }

    public static IBlockState parse(String s) {
        return CACHE.computeIfAbsent(s, StateParse::doParse);
    }

    private static IBlockState doParse(String s) {
        String id = s, props = "";
        int b = s.indexOf('[');
        if (b >= 0) {
            id = s.substring(0, b);
            props = s.substring(b + 1, s.length() - 1);
        }
        String sp = special(id, props);
        String to = sp != null ? sp : REMAP.get(id);
        if (sp != null) props = "";
        if (to != null && to.indexOf('|') >= 0) {      // "create:x|minecraft:y": the first block that exists (Create Legacy+ when loaded, else vanilla)
            String pick = null;
            for (String alt : to.split("\\|")) {
                int k = alt.indexOf('[');
                if (Block.getBlockFromName(k >= 0 ? alt.substring(0, k) : alt) != null) { pick = alt; break; }
            }
            to = pick;
        }
        if (to != null) {
            int b2 = to.indexOf('[');
            id = b2 >= 0 ? to.substring(0, b2) : to;
            String extra = b2 >= 0 ? to.substring(b2 + 1, to.length() - 1) : "";
            props = props.isEmpty() ? extra : extra.isEmpty() ? props : props + "," + extra;
        }
        Block block = Block.getBlockFromName(id);
        if (block == null) {
            MDG.LOG.warn("structure block {} does not exist on 1.12: air", id);
            return Blocks.AIR.getDefaultState();
        }
        IBlockState st = block.getDefaultState();
        if (props.isEmpty()) return st;
        for (String kv : props.split(",")) {
            int eq = kv.indexOf('=');
            if (eq <= 0) continue;
            String fixed = fixProp(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
            int e2 = fixed.indexOf('=');
            st = with(st, fixed.substring(0, e2), fixed.substring(e2 + 1));
        }
        return st;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState with(IBlockState st, String name, String value) {
        IProperty p = st.getBlock().getBlockState().getProperty(name);
        if (p == null) return st;
        com.google.common.base.Optional v = p.parseValue(value);
        return v.isPresent() ? st.withProperty(p, (Comparable) v.get()) : st;
    }
}
