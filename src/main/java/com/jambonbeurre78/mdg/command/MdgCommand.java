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
    public String getUsage(ICommandSender sender) { return "/mdg spawn <machine> [unformed] | fuel | start [radius] | stop [radius]"; }

    @Override
    public int getRequiredPermissionLevel() { return 2; }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) throw new WrongUsageException(getUsage(sender));
        World world = sender.getEntityWorld();
        switch (args[0]) {
            case "spawn": {
                MachineType t = args.length > 1 ? MachineType.byId(args[1]) : null;
                if (t == null || !t.formable()) throw new WrongUsageException("/mdg spawn <" + String.join("|", machineIds()) + "> [unformed]");
                spawn(world, sender, t, args.length < 3 || !args[2].equals("unformed"));
                sender.sendMessage(new TextComponentTranslation("command.mekanismdieselgenerators.spawned", new TextComponentTranslation("machine.mekanismdieselgenerators." + t.id())));
                break;
            }
            case "fuel": {
                int n = 0;
                for (TileGensetController be : engines(world, sender.getPosition(), 48)) {
                    Fluid f = null;
                    List<String> fuels = be.type().kind == MachineType.Kind.DIESEL ? com.jambonbeurre78.mdg.Config.DIESEL_FUELS : com.jambonbeurre78.mdg.Config.MACHINE_FUELS.get(be.type());
                    for (String name : fuels == null ? be.type().defaultFuels() : fuels) if ((f = FluidRegistry.getFluid(name)) != null) break;
                    if (f == null) continue;
                    be.fuelPort.fill(new FluidStack(f, be.fuelTank().getCapacity()), true);
                    be.coldPort.fill(new FluidStack(FluidRegistry.WATER, be.coldTank().getCapacity()), true);
                    be.fillStarter();
                    n++;
                }
                sender.sendMessage(new TextComponentTranslation("command.mekanismdieselgenerators.filled", n));
                break;
            }
            case "start":
            case "stop": {
                int r = args.length > 1 ? parseInt(args[1], 1, 48) : 48, n = 0;
                for (TileGensetController be : engines(world, sender.getPosition(), r)) {
                    be.setManual(args[0].equals("start"));
                    n++;
                }
                sender.sendMessage(new TextComponentTranslation("command.mekanismdieselgenerators." + (args[0].equals("start") ? "started" : "stopped"), n));
                break;
            }
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    private static List<String> machineIds() {
        List<String> l = new ArrayList<>();
        for (MachineType t : MachineType.values()) if (t.formable()) l.add(t.id());
        return l;
    }

    private static List<TileGensetController> engines(World world, BlockPos at, int r) {
        List<TileGensetController> l = new ArrayList<>();
        for (TileEntity te : world.loadedTileEntityList)
            if (te instanceof TileGensetController && te.getPos().distanceSq(at) <= (double) r * r) l.add((TileGensetController) te);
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
        if (args.length == 1) return getListOfStringsMatchingLastWord(args, "spawn", "fuel", "start", "stop");
        if (args.length == 2 && args[0].equals("spawn")) return getListOfStringsMatchingLastWord(args, machineIds());
        if (args.length == 3 && args[0].equals("spawn")) return getListOfStringsMatchingLastWord(args, "unformed");
        return Collections.emptyList();
    }
}
