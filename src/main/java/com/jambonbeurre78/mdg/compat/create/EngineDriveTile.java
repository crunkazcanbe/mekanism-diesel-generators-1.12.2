package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.genset.MachineData;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.Multiblock;
import com.jambonbeurre78.mdg.genset.TileGensetController;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;

import javax.annotation.Nullable;

/**
 * The output shaft of a petrol unit (TDI, petrol unit) when Create is loaded: a rotation source at Config motorRpm while
 * the engine runs; it draws the FE for the stress the network puts on it out of the engine (that is the engine's load),
 * torque up to 110 % of the engine's rating. Without Create the same cell hands out FE instead.
 * 1.12.2 port of upstream compat/create/TdiDriveEndBlockEntity; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class EngineDriveTile extends TileEntityKineticGeneratorBase {
    private BlockPos ctrl;
    private boolean running;
    private int needFe, drawnFe;

    /** SU at full rating: engine FE/t x 1.1 x SU per FE */
    static float capacitySu(MachineType t) { return (float) (TileGensetController.ratedFe(t) * 1.1 * Config.MOTOR_SU_PER_FE); }

    @Nullable
    private DriveEndBlock block() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof DriveEndBlock ? (DriveEndBlock) s.getBlock() : null;
    }

    @Nullable
    TileGensetController controller() {
        DriveEndBlock b = block();
        if (b == null) return null;
        if (ctrl == null) {
            MachineData.Cell c = b.cell(world, pos, world.getBlockState(pos));
            if (c == null) return null;
            EnumFacing f = world.getBlockState(pos).getValue(KineticBlock.FACING);
            ctrl = Multiblock.toWorld(Multiblock.origin(pos, f, c.local), f, MachineData.get(b.type).controller);
        }
        TileEntity te = world.isBlockLoaded(ctrl) ? world.getTileEntity(ctrl) : null;
        return te instanceof TileGensetController ? (TileGensetController) te : null;
    }

    @Nullable
    private EnumFacing shaft() {
        IBlockState s = world == null ? null : world.getBlockState(pos);
        return s != null && s.getBlock() instanceof KineticBlock ? ((KineticBlock) s.getBlock()).shaftSide(s) : null;
    }

    @Override
    public float getGeneratedSpeed() {
        EnumFacing f = shaft();
        if (!running || f == null) return 0;
        return f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? Config.MOTOR_RPM : -Config.MOTOR_RPM;
    }

    @Override
    public float calculateCapacity() {
        DriveEndBlock b = block();
        return this.lastCapacityProvided = b == null ? 0 : capacitySu(b.type) / Math.max(1, Config.MOTOR_RPM);
    }

    @Override
    public void tick() {
        super.tick();
        if (world.isRemote) return;
        TileGensetController c = controller();
        TileGensetController.EngineState st = c == null ? null : c.engineState();
        boolean want = st == TileGensetController.EngineState.IDLE || st == TileGensetController.EngineState.RUNNING;
        if (want != running) {
            running = want;
            updateGeneratedRotation();
            markDirty();
        }
        needFe = drawnFe = 0;
        if (running && c != null) {
            needFe = (int) Math.ceil(Math.max(0, stress) / Config.MOTOR_SU_PER_FE);
            c.shaftDemand(needFe);                                    // the engine's load
            drawnFe = c.energyPort.extractEnergy(needFe, false);
        }
    }

    String status() {
        return String.format("output shaft: %s, %.0f rpm, %d / %d FE/t from the engine%s", running ? "turning" : "stopped", Math.abs(getSpeed()), drawnFe, needFe,
                overstressed ? " (overstressed)" : "");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setBoolean("MdgRun", running);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        running = tag.getBoolean("MdgRun");
    }
}
