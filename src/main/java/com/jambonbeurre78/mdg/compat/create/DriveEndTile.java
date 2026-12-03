package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.genset.MachineData;
import com.jambonbeurre78.mdg.genset.Multiblock;
import com.jambonbeurre78.mdg.process.TileRefineryUnit;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

/**
 * Kinetic side of a process unit's drive end: Create stress = the unit's SU per rpm; every tick the shaft speed (0 when
 * overstressed) goes to the unit, which then runs on the shaft instead of FE.
 * New in the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class DriveEndTile extends TileEntityKinetic {
    private BlockPos ctrl;

    private DriveEndBlock block() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof DriveEndBlock ? (DriveEndBlock) s.getBlock() : null;
    }

    private TileRefineryUnit unit() {
        DriveEndBlock b = block();
        if (b == null) return null;
        if (ctrl == null) {
            MachineData.Cell c = b.cell(world, pos, world.getBlockState(pos));
            if (c == null) return null;
            EnumFacing f = world.getBlockState(pos).getValue(KineticBlock.FACING);
            ctrl = Multiblock.toWorld(Multiblock.origin(pos, f, c.local), f, MachineData.get(b.type).controller);
        }
        TileEntity te = world.isBlockLoaded(ctrl) ? world.getTileEntity(ctrl) : null;
        return te instanceof TileRefineryUnit ? (TileRefineryUnit) te : null;
    }

    @Override
    public float calculateImpact() {
        DriveEndBlock b = block();
        return this.lastStressApplied = b == null ? 0 : TileRefineryUnit.shaftImpact(b.type);
    }

    @Override
    public void tick() {
        super.tick();
        if (world.isRemote) return;
        TileRefineryUnit u = unit();
        if (u != null) u.shaftReport(getSpeed(), overstressed);
    }
}
