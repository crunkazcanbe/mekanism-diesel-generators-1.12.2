package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.genset.MachineData;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.Multiblock;
import com.jambonbeurre78.mdg.genset.TileProcessController;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;

import javax.annotation.Nullable;

/**
 * Drive end of a three-phase multiblock motor (75 kW medium, 370 kW, 5 MW synchronous): a rotation source at
 * Config motorRpm while the motor controller has FE and is not tripped / stopped by redstone; it draws the FE for the
 * stress on the network (SU / (efficiency x SU per FE)) and reports speed, stress and FE to the controller, which
 * heats the winding. 1.12.2 port of upstream compat/create/MotorDriveEndBlockEntity (no soft-start ramp or speed
 * scroll); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class MotorDriveTile extends TileEntityKineticGeneratorBase {
    private BlockPos ctrl;
    private boolean running;
    private int lowTicks;

    static float capacitySu(MachineType t) {
        return (float) (TileProcessController.motorMaxFe(t) * TileProcessController.motorEfficiency(t) * Config.MOTOR_SU_PER_FE);
    }

    @Nullable
    private DriveEndBlock block() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof DriveEndBlock ? (DriveEndBlock) s.getBlock() : null;
    }

    @Nullable
    private TileProcessController controller() {
        DriveEndBlock b = block();
        if (b == null) return null;
        if (ctrl == null) {
            MachineData.Cell c = b.cell(world, pos, world.getBlockState(pos));
            if (c == null) return null;
            EnumFacing f = world.getBlockState(pos).getValue(KineticBlock.FACING);
            ctrl = Multiblock.toWorld(Multiblock.origin(pos, f, c.local), f, MachineData.get(b.type).controller);
        }
        TileEntity te = world.isBlockLoaded(ctrl) ? world.getTileEntity(ctrl) : null;
        return te instanceof TileProcessController ? (TileProcessController) te : null;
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
        TileProcessController c = controller();
        DriveEndBlock b = block();
        if (c == null || b == null) {
            if (running) {
                running = false;
                updateGeneratedRotation();
            }
            return;
        }
        MachineType t = b.type;
        int max = TileProcessController.motorMaxFe(t);
        // hysteresis: starts from 1 s of full-load FE (or half the buffer), stops after 2 s without enough FE
        boolean want = c.motorEnabled() && (running ? lowTicks < 40 : c.energyStored() >= Math.min(max * 20, c.energyCap() / 2));
        if (want != running) {
            running = want;
            lowTicks = 0;
            updateGeneratedRotation();
            markDirty();
        }
        int got = 0;
        if (running) {
            double eff = TileProcessController.motorEfficiency(t);
            int need = Math.max(16, (int) Math.ceil(Math.max(0, Math.min(stress, capacity)) / (eff * Config.MOTOR_SU_PER_FE)));
            got = c.drawMotorEnergy(need);
            lowTicks = got < need ? lowTicks + 1 : 0;
        }
        c.motorReport(got, getSpeed(), stress, capacity, overstressed);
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
