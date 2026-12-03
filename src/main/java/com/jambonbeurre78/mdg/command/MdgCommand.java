package com.jambonbeurre78.mdg.command;

import com.jambonbeurre78.mdg.genset.*;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * /mdg spawn &lt;machine&gt; [unformed] | fuel | start [radius] | stop [radius] (operators): build a machine in front of you
 * (with an exhaust stack), fill nearby engines with fuel, start / stop them.
 * Modified for the 1.12.2 port (showcase / tower generator left out); based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public class MdgCommand extends CommandBase {
    @Override
    public String getName() { return "mdg"; }

    @Override
    public String getUsage(ICommandSender sender) { return "/mdg spawn <machine> [unformed] | fuel | start [radius] | stop [radius] | light <1-64> on|off | locate rig|refinery|hill_plant | dangling [radius] | spawn offshore_platform [red]|refinery_site|hill_plant"; }

    @Override
    public int getRequiredPermissionLevel() { return 2; }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) throw new WrongUsageException(getUsage(sender));
        World world = sender.getEntityWorld();
        switch (args[0]) {
            case "spawn": {
                if (args.length > 1 && args[1].equals("hill_plant")) {
                    Entity e = sender.getCommandSenderEntity();
                    int n = com.jambonbeurre78.mdg.worldgen.HillPlantGen.spawnNow((net.minecraft.world.WorldServer) world, sender.getPosition(),
                            e == null ? EnumFacing.NORTH : e.getHorizontalFacing());
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString("hill_plant: " + n + " blocks"));
                    break;
                }
                if (args.length > 1 && (args[1].equals("offshore_platform") || args[1].equals("refinery_site"))) {
                    com.jambonbeurre78.mdg.worldgen.Sites.Kind k = args[1].equals("refinery_site") ? com.jambonbeurre78.mdg.worldgen.Sites.Kind.REFINERY
                            : args.length > 2 && args[2].equals("red") ? com.jambonbeurre78.mdg.worldgen.Sites.Kind.OFFSHORE_RED : com.jambonbeurre78.mdg.worldgen.Sites.Kind.OFFSHORE;
                    int n = com.jambonbeurre78.mdg.worldgen.SiteGen.spawnNow((net.minecraft.world.WorldServer) world, k, sender.getPosition());
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString(k.prefix + ": " + n + " blocks"));
                    break;
                }
                MachineType t = args.length > 1 ? MachineType.byId(args[1]) : null;
                if (t == null || !t.formable()) throw new WrongUsageException("/mdg spawn <" + String.join("|", machineIds()) + "> [unformed]");
                spawn(world, sender, t, args.length < 3 || !args[2].equals("unformed"));
                sender.sendMessage(new TextComponentTranslation("command.mekanismdieselgenerators.spawned", new TextComponentTranslation("machine.mekanismdieselgenerators." + t.id())));
                break;
            }
            case "fuel": {
                int n = 0;
                for (TileGensetController be : engines(world, sender.getPosition(), 128)) {
                    Fluid f = null;
                    List<String> fuels = be.type().kind == MachineType.Kind.DIESEL ? com.jambonbeurre78.mdg.Config.DIESEL_FUELS : com.jambonbeurre78.mdg.Config.MACHINE_FUELS.get(be.type());
                    for (String name : fuels == null ? be.type().defaultFuels() : fuels) if ((f = FluidRegistry.getFluid(name)) != null) break;
                    if (f == null) continue;
                    be.fuelPort.fill(new FluidStack(f, be.fuelTank().getCapacity()), true);
                    be.coldPort.fill(new FluidStack(FluidRegistry.WATER, be.coldTank().getCapacity()), true);
                    be.fillStarter();
                    for (String g : com.jambonbeurre78.mdg.Config.W50_GAS) {          // dual fuel: gas too
                        Fluid gf = FluidRegistry.getFluid(g);
                        if (gf != null && be.gasPort.fill(new FluidStack(gf, be.gasTank().getCapacity()), true) > 0) break;
                    }
                    n++;
                }
                for (TileEntity te : world.loadedTileEntityList)
                    if (te instanceof com.jambonbeurre78.mdg.process.TileRefineryUnit && te.getPos().distanceSq(sender.getPosition().getX(), te.getPos().getY(), sender.getPosition().getZ()) <= 128 * 128) {
                        ((com.jambonbeurre78.mdg.process.TileRefineryUnit) te).demoFill(FluidRegistry.getFluid("crude_oil"));
                        n++;
                    } else if (te instanceof com.jambonbeurre78.mdg.machines.TilePortableGenset && te.getPos().distanceSq(sender.getPosition().getX(), te.getPos().getY(), sender.getPosition().getZ()) <= 128 * 128) {
                        com.jambonbeurre78.mdg.machines.TilePortableGenset pg = (com.jambonbeurre78.mdg.machines.TilePortableGenset) te;
                        for (String f : com.jambonbeurre78.mdg.Config.PORTABLE_FUELS)
                            if (FluidRegistry.getFluid(f) != null && pg.fuelTank().fill(new FluidStack(FluidRegistry.getFluid(f), pg.fuelTank().getCapacity()), true) > 0) break;
                        n++;
                    } else if (te instanceof com.jambonbeurre78.mdg.machines.TileFuelMachine && te.getPos().distanceSq(sender.getPosition().getX(), te.getPos().getY(), sender.getPosition().getZ()) <= 128 * 128) {
                        ((com.jambonbeurre78.mdg.machines.TileFuelMachine) te).demoFill();
                        n++;
                    } else if (te instanceof com.jambonbeurre78.mdg.genset.TileProcessController && ((com.jambonbeurre78.mdg.genset.TileProcessController) te).type().isMotor()
                            && te.getPos().distanceSq(sender.getPosition().getX(), te.getPos().getY(), sender.getPosition().getZ()) <= 128 * 128) {
                        ((com.jambonbeurre78.mdg.genset.TileProcessController) te).demoFill();
                        n++;
                    }
                sender.sendMessage(new TextComponentTranslation("command.mekanismdieselgenerators.filled", n));
                break;
            }
            case "start":
            case "stop": {
                int r = args.length > 1 ? parseInt(args[1], 1, 160) : 48, n = 0;
                for (TileGensetController be : engines(world, sender.getPosition(), r)) {
                    be.setManual(args[0].equals("start"));
                    n++;
                }
                sender.sendMessage(new TextComponentTranslation("command.mekanismdieselgenerators." + (args[0].equals("start") ? "started" : "stopped"), n));
                break;
            }
            case "status": {
                int r = args.length > 1 ? parseInt(args[1], 1, 256) : 16, n = 0, working = 0;
                for (TileEntity te : world.loadedTileEntityList) {
                    if (!(te instanceof com.jambonbeurre78.mdg.process.TileRefineryUnit) || te.getPos().distanceSq(sender.getPosition()) > r * r) continue;
                    com.jambonbeurre78.mdg.process.TileRefineryUnit u = (com.jambonbeurre78.mdg.process.TileRefineryUnit) te;
                    n++;
                    if (u.working()) working++;
                    java.util.List<net.minecraft.util.text.ITextComponent> lines = u.statusLines();
                    lines.get(0).appendText(" @" + te.getPos().getX() + "," + te.getPos().getY() + "," + te.getPos().getZ());
                    if (args.length > 2) for (net.minecraft.util.text.ITextComponent l : lines) sender.sendMessage(l);
                    else sender.sendMessage(lines.get(0));
                }
                for (TileGensetController be : engines(world, sender.getPosition(), r))
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString(be.type().id() + ": " + be.engineState() + " " + Math.round(be.kw()) + " kW " + be.issue() + " fuel " + be.fuelTank().getFluidAmount() + " starter " + be.starterPercent() + "% manual " + be.manualOn() + " powered " + be.powered() + (be.type().oilLoop() ? " oil loop " + be.oilFlow() + "/" + be.oilLoopNeed() + " mB/t, sump " + Math.round(be.maintenance().oil() * 100) + "%" : "") + " @" + be.getPos().getX() + "," + be.getPos().getY() + "," + be.getPos().getZ()));
                for (TileEntity te : world.loadedTileEntityList) {
                    if (te.getPos().distanceSq(sender.getPosition()) > r * r) continue;
                    if (te instanceof com.jambonbeurre78.mdg.genset.TileProcessController && ((com.jambonbeurre78.mdg.genset.TileProcessController) te).type().isMotor())
                        sender.sendMessage(((com.jambonbeurre78.mdg.genset.TileProcessController) te).statusLines().get(0));
                    else if (net.minecraftforge.fml.common.Loader.isModLoaded("create")) {
                        String s = com.jambonbeurre78.mdg.compat.create.CreateCompat.status(te);
                        if (s != null) sender.sendMessage(new net.minecraft.util.text.TextComponentString(s + " @" + te.getPos().getX() + "," + te.getPos().getY() + "," + te.getPos().getZ()
                                + (te.isInvalid() ? " INVALID" : "") + (world.getTileEntity(te.getPos()) != te ? " STALE" : "")));
                    }
                }
                sender.sendMessage(new net.minecraft.util.text.TextComponentString(working + " / " + n + " units working"));
                break;
            }
            case "ports": {          // every port of the machines near you: where it faces and what is there (pipe / cable / nothing)
                int r = args.length > 1 ? parseInt(args[1], 1, 64) : 8;
                for (TileEntity te : new java.util.ArrayList<>(world.loadedTileEntityList)) {
                    if (te.getPos().distanceSq(sender.getPosition()) > r * r) continue;
                    net.minecraft.block.state.IBlockState st = world.getBlockState(te.getPos());
                    if (!(st.getBlock() instanceof com.jambonbeurre78.mdg.genset.FormedPartBlock)) continue;
                    com.jambonbeurre78.mdg.genset.FormedPartBlock b = (com.jambonbeurre78.mdg.genset.FormedPartBlock) st.getBlock();
                    com.jambonbeurre78.mdg.genset.MachineData data = com.jambonbeurre78.mdg.genset.MachineData.get(b.type);
                    EnumFacing f = st.getValue(com.jambonbeurre78.mdg.genset.FormedPartBlock.FACING);
                    BlockPos o = com.jambonbeurre78.mdg.genset.Multiblock.origin(te.getPos(), f, data.controller);
                    if (!o.add(com.jambonbeurre78.mdg.genset.Multiblock.toWorld(BlockPos.ORIGIN, f, data.controller)).equals(te.getPos())) continue;
                    if (!(te instanceof com.jambonbeurre78.mdg.genset.TileGensetController || te instanceof com.jambonbeurre78.mdg.process.TileRefineryUnit
                            || te instanceof com.jambonbeurre78.mdg.genset.TileProcessController)) continue;
                    StringBuilder sb = new StringBuilder(b.type.id() + " facing " + f.getName() + ":");
                    for (com.jambonbeurre78.mdg.genset.MachineData.Port p : data.ports) {
                        EnumFacing face = com.jambonbeurre78.mdg.genset.Multiblock.toWorld(f, p.face);
                        BlockPos n = com.jambonbeurre78.mdg.genset.Multiblock.toWorld(o, f, p.local).offset(face);
                        sb.append(" ").append(p.kind.name().toLowerCase(java.util.Locale.ROOT)).append("@").append(n.getX()).append(",").append(n.getY()).append(",").append(n.getZ())
                                .append("=").append(world.getBlockState(n).getBlock().getRegistryName().getPath());
                    }
                    com.jambonbeurre78.mdg.MDG.LOG.info(sb.toString());
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString(sb.toString()));
                }
                break;
            }
            case "pipe": {          // a pipe's network: every end and what it is (source / destination / no handler), also in the log
                if (args.length < 4) throw new WrongUsageException("/mdg pipe <x> <y> <z>");
                BlockPos at = parseBlockPos(sender, args, 1, false);
                if (!(world.getTileEntity(at) instanceof com.jambonbeurre78.mdg.pipe.FluidPipeTile)) {
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString("no fluid pipe at " + at));
                    break;
                }
                sender.sendMessage(com.jambonbeurre78.mdg.pipe.FluidPipeNetwork.status(world, at));
                break;
            }
            case "flows": {          // every fluid network within r: its ends, as one log line each (debugging generated sites)
                int r = args.length > 1 ? parseInt(args[1], 1, 256) : 32, nets = 0;
                java.util.Set<com.jambonbeurre78.mdg.pipe.FluidPipeNetwork> done = new java.util.HashSet<>();
                for (TileEntity te : new java.util.ArrayList<>(world.loadedTileEntityList)) {
                    if (!(te instanceof com.jambonbeurre78.mdg.pipe.FluidPipeTile) || te.getPos().distanceSq(sender.getPosition()) > r * r) continue;
                    String l = com.jambonbeurre78.mdg.pipe.FluidPipeNetwork.describe(world, te.getPos(), done);
                    if (l == null) continue;
                    com.jambonbeurre78.mdg.MDG.LOG.info(l);
                    nets++;
                }
                sender.sendMessage(new net.minecraft.util.text.TextComponentString(nets + " fluid networks written to the log"));
                break;
            }
            case "dangling": {          // pipe / cable / tube ends that face nothing they join, with the template's blocks there (log)
                int r = args.length > 1 ? parseInt(args[1], 1, 256) : 32;
                int[] n = dangling(world, sender.getPosition(), r);
                sender.sendMessage(new net.minecraft.util.text.TextComponentString(n[0] + " dangling ends of " + n[1] + " pipe / cable / tube cells written to the log: "
                        + n[2] + " LOST (the template joins them), " + n[3] + " OURS (placed by the port), " + n[4] + " TPL-END (the original ends the same)"));
                break;
            }
            case "floating": {          // every pipe / cable / tube cell that does not visibly touch what it should, by kind (log "FLOAT <kind> ...")
                int r = args.length > 1 ? parseInt(args[1], 1, 256) : 32;
                java.util.Map<String, Integer> n = floating(world, sender.getPosition(), r);
                sender.sendMessage(new net.minecraft.util.text.TextComponentString("floating: " + n + " (details in the log)"));
                break;
            }
            case "palette": {          // every block of the generated sites' templates and what it becomes here, one log line per distinct entry
                java.util.Map<String, String> out = new java.util.TreeMap<>();
                for (com.jambonbeurre78.mdg.worldgen.Sites.Kind k : com.jambonbeurre78.mdg.worldgen.Sites.Kind.values())
                    for (String t : com.jambonbeurre78.mdg.worldgen.Sites.tiles(k).keySet())
                        for (String raw : com.jambonbeurre78.mdg.worldgen.SiteTemplate.get(t).raw)
                            out.put(k.prefix + " " + raw, com.jambonbeurre78.mdg.util.StateParse.parse(raw).toString());
                com.google.gson.JsonObject plant = new com.google.gson.JsonParser().parse(new java.io.InputStreamReader(
                        getClass().getResourceAsStream("/data/" + com.jambonbeurre78.mdg.MDG.MODID + "/hill_plant/plant.json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                com.google.gson.JsonArray hp = plant.getAsJsonArray("palette");
                for (int i = 0; i < hp.size(); i++)
                    out.put("hill_plant " + hp.get(i).getAsString(), String.valueOf(com.jambonbeurre78.mdg.worldgen.hillplant.HillPlantData.get().palette.get(i)));
                for (String hv : new String[]{"large_hv_tower_corner", "large_hv_tower", "medium_lattice_tower", "small_distribution_pole", "step_down_transformer", "step_up_transformer", "xl_hv_tower_corner", "xl_hv_tower"}) {
                    com.google.gson.JsonObject o = new com.google.gson.JsonParser().parse(new java.io.InputStreamReader(
                            getClass().getResourceAsStream("/data/" + com.jambonbeurre78.mdg.MDG.MODID + "/hv_templates/" + hv + ".json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    for (com.google.gson.JsonElement e : o.getAsJsonArray("palette"))
                        if (!e.getAsString().startsWith("@") && !e.getAsString().startsWith(com.jambonbeurre78.mdg.MDG.MODID + ":hv_line_connector"))
                            out.put("hv " + e.getAsString(), com.jambonbeurre78.mdg.util.StateParse.parse(e.getAsString()).toString());
                }
                int air = 0;
                for (java.util.Map.Entry<String, String> e : out.entrySet()) {
                    com.jambonbeurre78.mdg.MDG.LOG.info("PALETTE {} -> {}", e.getKey(), e.getValue());
                    if (e.getValue().equals("minecraft:air")) air++;
                }
                sender.sendMessage(new net.minecraft.util.text.TextComponentString(out.size() + " palette entries written to the log, " + air + " to air"));
                break;
            }
            case "cable": {          // a cable's network: cables, givers, fed, moving, capacity
                if (args.length < 4) throw new WrongUsageException("/mdg cable <x> <y> <z>");
                BlockPos at = parseBlockPos(sender, args, 1, false);
                if (!(world.getBlockState(at).getBlock() instanceof com.jambonbeurre78.mdg.cable.PowerCableBlock)) {
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString("no power cable at " + at));
                    break;
                }
                sender.sendMessage(com.jambonbeurre78.mdg.cable.PowerCableNetwork.status(world, at));
                break;
            }
            case "hvline": {
                com.jambonbeurre78.mdg.worldgen.HvGen.planHere((net.minecraft.world.WorldServer) world, sender.getPosition());
                sender.sendMessage(new net.minecraft.util.text.TextComponentString("HV line planned from here (see the log); towers go up as their chunks load"));
                break;
            }
            case "locate": {
                if (args.length > 1 && args[1].equals("hill_plant")) {
                    if (!com.jambonbeurre78.mdg.Config.HILL_PLANT) {
                        sender.sendMessage(new net.minecraft.util.text.TextComponentString("hill plant world generation is off (config worldgen.hillPlant)"));
                        break;
                    }
                    BlockPos at = com.jambonbeurre78.mdg.worldgen.HillPlantGen.locate(world, sender.getPosition(), 12);
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString(at == null ? "no hill_plant within 12 regions"
                            : "hill_plant at " + at.getX() + " " + at.getZ() + " (" + Math.round(Math.sqrt(at.distanceSq(sender.getPosition().getX(), at.getY(), sender.getPosition().getZ()))) + " blocks)"));
                    break;
                }
                if (args.length > 1 && args[1].equals("hvline")) {
                    BlockPos t = com.jambonbeurre78.mdg.worldgen.HvGen.nearest(world, sender.getPosition());
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString(t == null ? "no HV line still being built" : "HV tower at " + t.getX() + " " + t.getZ()));
                    break;
                }
                com.jambonbeurre78.mdg.worldgen.Sites.Kind k = args.length > 1 && args[1].equals("refinery") ? com.jambonbeurre78.mdg.worldgen.Sites.Kind.REFINERY
                        : com.jambonbeurre78.mdg.worldgen.Sites.Kind.OFFSHORE;
                boolean red = k.offshore() && args.length > 2 && args[2].equals("red");      // /mdg locate rig red: the nearest red platform
                BlockPos at = com.jambonbeurre78.mdg.worldgen.SiteGen.locate(world, k, sender.getPosition(), 12, red);
                sender.sendMessage(new net.minecraft.util.text.TextComponentString(at == null ? "no " + (red ? "red " : "") + k.prefix + " within 12 regions"
                        : (red ? "red " : "") + k.prefix + " at " + at.getX() + " " + at.getZ() + " (" + Math.round(Math.sqrt(at.distanceSq(sender.getPosition().getX(), at.getY(), sender.getPosition().getZ()))) + " blocks)"));
                break;
            }
            case "light": {
                if (args.length < 3) throw new WrongUsageException("/mdg light <1-64> on|off");
                int ch = parseInt(args[1], 1, com.jambonbeurre78.mdg.lights.LightChannels.MAX);
                boolean on = args[2].equals("on");
                com.jambonbeurre78.mdg.lights.LightChannels.setChannel(world, ch, on);
                sender.sendMessage(new TextComponentTranslation("message.mekanismdieselgenerators.light.channel", ch,
                        new TextComponentTranslation("message.mekanismdieselgenerators.light." + (on ? "on" : "off"))));
                break;
            }
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    /**
     * /mdg dangling: every MDG pipe / cable / item tube cell within r that is a dead end (at most one side joined) or
     * that the site's template shows joined on a side that is not joined here. One log line each ("DANGLING ..."): the
     * open side(s), the block there now, and inside a refinery / platform the template's own (1.21) block there and on
     * this cell, so a dropped or mis-mapped palette entry shows. Returns {dangling, cells}.
     */
    private static int[] dangling(World world, BlockPos at, int r) {
        int bad = 0, cells = 0, lost = 0, ours = 0, tplEnd = 0;
        for (TileEntity te : new ArrayList<>(world.loadedTileEntityList)) {
            if (!(te instanceof com.jambonbeurre78.mdg.pipe.ConnectorTile) || te.getPos().distanceSq(at) > (double) r * r) continue;
            com.jambonbeurre78.mdg.pipe.ConnectorTile c = (com.jambonbeurre78.mdg.pipe.ConnectorTile) te;
            BlockPos p = te.getPos();
            cells++;
            String here = tplAt(world, p);
            int joined = 0;
            for (EnumFacing d : EnumFacing.values()) if (c.connected(d)) joined++;
            List<EnumFacing> open = new ArrayList<>();
            for (EnumFacing d : EnumFacing.values()) {
                if (c.connected(d)) continue;
                String tv = here == null ? null : templateSide(here, d);
                boolean tplJoined = tv != null && !tv.equals("none") && !tv.equals("false");
                // a dead end: its open side is straight on from its only arm (or every side when alone)
                boolean deadEnd = joined == 0 || joined == 1 && c.connected(d.getOpposite());
                if (tplJoined || deadEnd) open.add(d);
            }
            if (open.isEmpty() || joined >= 2 && !anyTemplateLost(world, p, here, c)) continue;
            bad++;
            // LOST: a side the template joins is open here; OURS: a cell the port placed (not in the template); TPL-END: the original ends the same way
            String why = anyTemplateLost(world, p, here, c) ? "LOST" : here == null || !here.contains("[") ? "OURS" : "TPL-END";
            if (why.equals("LOST")) lost++;
            else if (why.equals("OURS")) ours++;
            else tplEnd++;
            StringBuilder sb = new StringBuilder("DANGLING ").append(why).append(" ").append(world.getBlockState(p).getBlock().getRegistryName().getPath())
                    .append(" @").append(p.getX()).append(",").append(p.getY()).append(",").append(p.getZ()).append(" joined ").append(joined);
            Object[] site = com.jambonbeurre78.mdg.worldgen.SiteGen.siteAt(world, p);
            if (site != null) {
                BlockPos l = p.subtract((BlockPos) site[1]);
                sb.append(" ").append(((com.jambonbeurre78.mdg.worldgen.Sites.Kind) site[0]).prefix).append(" local ").append(l.getX()).append(",").append(l.getY()).append(",").append(l.getZ());
            }
            if (here != null) sb.append(" tpl ").append(here);
            for (EnumFacing d : open) {
                BlockPos nb = p.offset(d);
                sb.append(" | ").append(d.getName()).append(": ").append(world.getBlockState(nb).getBlock().getRegistryName())
                        .append(" tplside ").append(here == null ? "?" : templateSide(here, d));
                sb.append(" tpl ").append(tplAt(world, nb));
                TileEntity nt = world.getTileEntity(nb);
                if (nt != null) {      // what the neighbour's tile offers on this side (fluid / energy / items) and its own facing, if it keeps one
                    EnumFacing s = d.getOpposite();
                    sb.append(" te ").append(nt.getClass().getSimpleName()).append(" fluid ").append(nt.hasCapability(net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, s))
                            .append(" fe ").append(nt.hasCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY, s))
                            .append(" items ").append(nt.hasCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, s));
                    try {
                        sb.append(" facing ").append(nt.getClass().getField("facing").get(nt));
                    } catch (ReflectiveOperationException ignored) {
                    }
                }
            }
            com.jambonbeurre78.mdg.MDG.LOG.info(sb.toString());
        }
        return new int[]{bad, cells, lost, ours, tplEnd};
    }

    /**
     * /mdg floating: pipe / cable / tube cells that do not visibly touch what they should. Kinds: END-AIR (a dead end in
     * the open), END-FACE (a dead end flat against a block it does not join), GAP (in line with a pipe of the same kind
     * it does not join: a break in a run), TOUCH (runs into the side of a pipe it does not join), PORT-HOLLOW (joined to a
     * port whose block draws nothing on that face: air cell, bounding block), PORT:<block> (every joined port, by block,
     * so each machine's port can be looked at once). Counts per kind; one log line per cell.
     */
    private static java.util.Map<String, Integer> floating(World world, BlockPos at, int r) {
        java.util.Map<String, Integer> n = new java.util.TreeMap<>();
        java.util.Set<String> portKinds = new java.util.HashSet<>();
        java.util.Map<BlockPos, Boolean> horizontal = new java.util.HashMap<>();
        for (TileEntity te : new ArrayList<>(world.loadedTileEntityList)) {
            if (!(te instanceof com.jambonbeurre78.mdg.pipe.ConnectorTile) || te.getPos().distanceSq(at) > (double) r * r) continue;
            com.jambonbeurre78.mdg.pipe.ConnectorTile c = (com.jambonbeurre78.mdg.pipe.ConnectorTile) te;
            BlockPos p = te.getPos();
            net.minecraft.block.Block me = world.getBlockState(p).getBlock();
            int joined = 0;
            for (EnumFacing d : EnumFacing.values()) if (c.connected(d)) joined++;
            if (me instanceof com.jambonbeurre78.mdg.pipe.FluidPipeBlock && !c.connected(EnumFacing.UP) && !c.connected(EnumFacing.DOWN)) {
                boolean held = !c.supportKey().isEmpty();
                for (EnumFacing d : EnumFacing.values()) held |= "port".equals(c.side(d));
                n.merge(held ? "HELD" : "UNHELD", 1, Integer::sum);      // a horizontal line cell: something under / beside / over it holds it, or not
                horizontal.put(p, held);
            }
            if (c.connected(EnumFacing.UP) && !c.connected(EnumFacing.DOWN) && !c.supportKey().startsWith("down:")) {
                // VEND-<n>: a line that comes down and stops n blocks over the floor (0 = in the cell right on it)
                int gap = 0;
                BlockPos q = p.down();
                while (gap < 6 && (world.isAirBlock(q) || world.getBlockState(q).getMaterial().isReplaceable())) { gap++; q = q.down(); }
                String kind = "VEND-" + (gap >= 6 ? "6+" : gap);
                n.merge(kind, 1, Integer::sum);
                com.jambonbeurre78.mdg.MDG.LOG.info("FLOAT " + kind + " " + me.getRegistryName().getPath() + " @" + p.getX() + "," + p.getY() + "," + p.getZ() + " -> " + world.getBlockState(q).getBlock().getRegistryName() + " side " + c.side(EnumFacing.DOWN) + " support " + c.supportKey()
                        + " | tpl " + tplAt(world, p) + " | tpl below " + tplAt(world, p.down()) + " | tpl below2 " + tplAt(world, p.down(2)));
            }
            for (EnumFacing d : EnumFacing.values()) {
                BlockPos nb = p.offset(d);
                net.minecraft.block.state.IBlockState ns = world.getBlockState(nb);
                String kind = null;
                if (com.jambonbeurre78.mdg.pipe.ConnectorBlock.CAP.equals(c.side(d))) kind = "CAPPED";
                else if (com.jambonbeurre78.mdg.pipe.ConnectorBlock.BLIND.equals(c.side(d))) kind = "BLIND";
                else if (c.connected(d)) {
                    if (!"port".equals(c.side(d)) && !"pull".equals(c.side(d))) continue;
                    if (ns.getBlock().isAir(ns, world, nb) || ns.getRenderType() == net.minecraft.util.EnumBlockRenderType.INVISIBLE) kind = "PORT-HOLLOW";
                    else if (portKinds.add(ns.getBlock().getRegistryName() + "")) kind = "PORT:" + ns.getBlock().getRegistryName();
                    else continue;
                } else if (ns.getBlock() == me || ns.getBlock() instanceof com.jambonbeurre78.mdg.pipe.ConnectorBlock && ns.getBlock().getClass() == me.getClass()) {
                    TileEntity nt = world.getTileEntity(nb);
                    int real = 0;
                    for (EnumFacing e : EnumFacing.values()) if (c.joins(e)) real++;
                    boolean mine = c.joins(d.getOpposite()) || real == 0;
                    boolean theirs = nt instanceof com.jambonbeurre78.mdg.pipe.ConnectorTile && ((com.jambonbeurre78.mdg.pipe.ConnectorTile) nt).joins(d);
                    if (mine && theirs) kind = "GAP";
                    else if (mine) kind = "TOUCH";
                    else continue;
                } else if (joined <= 1 && (joined == 0 || c.connected(d.getOpposite()))) {
                    kind = ns.getBlock().isAir(ns, world, nb) || !ns.isSideSolid(world, nb, d.getOpposite()) ? "END-AIR" : "END-FACE";
                } else continue;
                n.merge(kind.startsWith("PORT:") ? "PORT-KINDS" : kind, 1, Integer::sum);
                StringBuilder sb = new StringBuilder("FLOAT ").append(kind).append(' ').append(me.getRegistryName().getPath())
                        .append(" @").append(p.getX()).append(',').append(p.getY()).append(',').append(p.getZ()).append(' ').append(d.getName())
                        .append(" -> ").append(ns.getBlock().getRegistryName()).append(" core ").append(c.core());
                Object[] site = com.jambonbeurre78.mdg.worldgen.SiteGen.siteAt(world, p);
                if (site != null) {
                    BlockPos l = p.subtract((BlockPos) site[1]);
                    sb.append(' ').append(((com.jambonbeurre78.mdg.worldgen.Sites.Kind) site[0]).prefix).append(" local ").append(l.getX()).append(',').append(l.getY()).append(',').append(l.getZ());
                }
                com.jambonbeurre78.mdg.MDG.LOG.info(sb.toString());
            }
        }
        // FREE-SPAN: a horizontal line cell with nothing holding it and no held / vertical cell within 2 along the line (it hangs in the air)
        for (java.util.Map.Entry<BlockPos, Boolean> e : horizontal.entrySet()) {
            if (e.getValue()) continue;
            boolean near = false;
            java.util.List<BlockPos> front = java.util.Collections.singletonList(e.getKey());
            java.util.Set<BlockPos> seen = new java.util.HashSet<>(front);
            for (int step = 0; step < 2 && !near; step++) {
                java.util.List<BlockPos> next = new ArrayList<>();
                for (BlockPos q : front) {
                    TileEntity qt = world.getTileEntity(q);
                    if (!(qt instanceof com.jambonbeurre78.mdg.pipe.ConnectorTile)) continue;
                    for (EnumFacing d : EnumFacing.HORIZONTALS) {
                        if (!((com.jambonbeurre78.mdg.pipe.ConnectorTile) qt).joins(d) || !seen.add(q.offset(d))) continue;
                        Boolean h = horizontal.get(q.offset(d));
                        if (h == null || h) near = true;      // held, or not a horizontal line cell (a riser / a port end)
                        next.add(q.offset(d));
                    }
                }
                front = next;
            }
            if (near) continue;
            n.merge("FREE-SPAN", 1, Integer::sum);
            BlockPos p = e.getKey();
            StringBuilder sb = new StringBuilder("FLOAT FREE-SPAN ").append(world.getBlockState(p).getBlock().getRegistryName().getPath()).append(" @").append(p.getX()).append(',').append(p.getY()).append(',').append(p.getZ());
            Object[] site = com.jambonbeurre78.mdg.worldgen.SiteGen.siteAt(world, p);
            if (site != null) {
                BlockPos l = p.subtract((BlockPos) site[1]);
                sb.append(" local ").append(l.getX()).append(',').append(l.getY()).append(',').append(l.getZ());
            }
            com.jambonbeurre78.mdg.MDG.LOG.info(sb.toString());
        }
        return n;
    }

    /** the site template's own (1.21) block at p (refinery / platform / hill plant), null when p is in none */
    @Nullable
    private static String tplAt(World world, BlockPos p) {
        Object[] site = com.jambonbeurre78.mdg.worldgen.SiteGen.siteAt(world, p);
        if (site != null) return com.jambonbeurre78.mdg.worldgen.Sites.templateAt((com.jambonbeurre78.mdg.worldgen.Sites.Kind) site[0], p.subtract((BlockPos) site[1]));
        return com.jambonbeurre78.mdg.worldgen.HillPlantGen.templateAt(world, p);
    }

    /** the template cell's value for side d ("pipe", "port", "none", ...), null when it has none */
    @Nullable
    private static String templateSide(@Nullable String raw, EnumFacing d) {
        if (raw == null) return null;
        int b = raw.indexOf('[');
        if (b < 0) return null;
        for (String kv : raw.substring(b + 1, raw.length() - 1).split(","))
            if (kv.startsWith(d.getName() + "=")) return kv.substring(d.getName().length() + 1);
        return null;
    }

    /** a side the template joins is open here, and the template has something there to join (a port facing air in the template is the original's own loose end) */
    private static boolean anyTemplateLost(World world, BlockPos p, @Nullable String raw, com.jambonbeurre78.mdg.pipe.ConnectorTile c) {
        for (EnumFacing d : EnumFacing.values()) {
            String v = templateSide(raw, d);
            if (v == null || v.equals("none") || v.equals("false") || c.connected(d)) continue;
            String there = tplAt(world, p.offset(d));
            if (there != null && !there.equals("minecraft:air") && !there.endsWith("(none)")) return true;
        }
        return false;
    }

    private static List<String> machineIds() {
        List<String> l = new ArrayList<>();
        for (MachineType t : MachineType.values()) if (t.formable()) l.add(t.id());
        return l;
    }

    private static List<TileGensetController> engines(World world, BlockPos at, int r) {
        List<TileGensetController> l = new ArrayList<>();
        for (TileEntity te : world.loadedTileEntityList)
            if (te instanceof TileGensetController && te.getPos().distanceSq(at.getX(), te.getPos().getY(), at.getZ()) <= (double) r * r) l.add((TileGensetController) te);
        return l;
    }

    private static void spawn(World world, ICommandSender sender, MachineType type, boolean formed) {
        Entity e = sender.getCommandSenderEntity();
        EnumFacing look = e != null ? e.getHorizontalFacing() : EnumFacing.NORTH, facing = look.getOpposite();
        MachineData data = MachineData.get(type);
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        for (MachineData.Cell c : data.cells) {
            minX = Math.min(minX, c.local.getX());
            maxX = Math.max(maxX, c.local.getX());
        }
        BlockPos base = sender.getPosition().offset(look, 3);
        BlockPos origin = base.subtract(new BlockPos((minX + maxX) / 2, 0, 0).rotate(Multiblock.rotation(facing)));
        for (MachineData.Cell c : data.cells)
            world.setBlockState(Multiblock.toWorld(origin, facing, c.local), c.airCell() ? Blocks.AIR.getDefaultState() : ModBlocks.construction(c.symbol).getDefaultState(), 3);
        if (formed && Multiblock.formAt(world, type, origin, facing, null) && data.outlet != null) {
            BlockPos out = Multiblock.toWorld(origin, facing, data.outlet);       // a pipe and an open stack on the outlet
            world.setBlockState(out.up(), net.minecraft.block.Block.getBlockFromName("mekanismdieselgenerators:exhaust_pipe").getDefaultState(), 3);
            world.setBlockState(out.up(2), net.minecraft.block.Block.getBlockFromName("mekanismdieselgenerators:exhaust_stack").getDefaultState(), 3);
        }
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos target) {
        if (args.length == 1) return getListOfStringsMatchingLastWord(args, "spawn", "fuel", "start", "stop", "light", "locate", "status", "hvline", "ports", "pipe", "flows", "cable", "palette", "dangling", "floating");
        if (args.length == 2 && args[0].equals("locate")) return getListOfStringsMatchingLastWord(args, "rig", "refinery", "hill_plant", "hvline");
        if (args.length == 3 && args[0].equals("light")) return getListOfStringsMatchingLastWord(args, "on", "off");
        if (args.length == 2 && args[0].equals("spawn")) {
            List<String> l = new ArrayList<>(machineIds());
            l.add("offshore_platform");
            l.add("refinery_site");
            l.add("hill_plant");
            return getListOfStringsMatchingLastWord(args, l);
        }
        if (args.length == 3 && args[0].equals("spawn")) return getListOfStringsMatchingLastWord(args, "unformed");
        return Collections.emptyList();
    }
}
