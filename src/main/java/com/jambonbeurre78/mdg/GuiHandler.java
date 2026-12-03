package com.jambonbeurre78.mdg;

import com.jambonbeurre78.mdg.genset.TileGensetController;
import com.jambonbeurre78.mdg.menu.ContainerGenset;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;

import javax.annotation.Nullable;

/** Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public class GuiHandler implements IGuiHandler {
    public static final int GENSET = 0, TOWER = 1, PROCESS = 2, FUEL = 3, UNIT = 4, CABINET = 5;

    @Nullable
    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
        if (viewer(id, player, te) != null) return viewer(id, player, te);
        if (id == FUEL && te instanceof com.jambonbeurre78.mdg.machines.TileFuelMachine)
            return new com.jambonbeurre78.mdg.menu.ContainerFuelMachine(player.inventory, (com.jambonbeurre78.mdg.machines.TileFuelMachine) te);
        if (id == PROCESS && te instanceof com.jambonbeurre78.mdg.genset.TileProcessController)
            return new com.jambonbeurre78.mdg.menu.ContainerProcess(player.inventory, (com.jambonbeurre78.mdg.genset.TileProcessController) te);
        if (id == TOWER && te instanceof com.jambonbeurre78.mdg.cooling.TileTowerController)
            return new com.jambonbeurre78.mdg.menu.ContainerTower(player.inventory, (com.jambonbeurre78.mdg.cooling.TileTowerController) te);
        return id == GENSET && te instanceof TileGensetController ? new ContainerGenset(player.inventory, (TileGensetController) te) : null;
    }

    @Nullable
    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
        com.jambonbeurre78.mdg.menu.ContainerViewer v = viewer(id, player, te);
        if (v != null) return id == UNIT ? new com.jambonbeurre78.mdg.client.gui.GuiRefineryUnit(v) : new com.jambonbeurre78.mdg.client.gui.GuiCabinet(v);
        if (id == FUEL && te instanceof com.jambonbeurre78.mdg.machines.TileFuelMachine)
            return new com.jambonbeurre78.mdg.client.gui.GuiFuelMachine(new com.jambonbeurre78.mdg.menu.ContainerFuelMachine(player.inventory, (com.jambonbeurre78.mdg.machines.TileFuelMachine) te));
        if (id == PROCESS && te instanceof com.jambonbeurre78.mdg.genset.TileProcessController)
            return new com.jambonbeurre78.mdg.client.gui.GuiProcess(new com.jambonbeurre78.mdg.menu.ContainerProcess(player.inventory, (com.jambonbeurre78.mdg.genset.TileProcessController) te));
        if (id == TOWER && te instanceof com.jambonbeurre78.mdg.cooling.TileTowerController)
            return new com.jambonbeurre78.mdg.client.gui.GuiTower(new com.jambonbeurre78.mdg.menu.ContainerTower(player.inventory, (com.jambonbeurre78.mdg.cooling.TileTowerController) te));
        return id == GENSET && te instanceof TileGensetController
                ? new com.jambonbeurre78.mdg.client.gui.GuiGenset(new ContainerGenset(player.inventory, (TileGensetController) te)) : null;
    }

    @Nullable
    private static com.jambonbeurre78.mdg.menu.ContainerViewer viewer(int id, EntityPlayer player, TileEntity te) {
        if (id == UNIT && te instanceof com.jambonbeurre78.mdg.process.TileRefineryUnit) {
            com.jambonbeurre78.mdg.process.TileRefineryUnit u = (com.jambonbeurre78.mdg.process.TileRefineryUnit) te;
            return new com.jambonbeurre78.mdg.menu.ContainerViewer(player.inventory, te, com.jambonbeurre78.mdg.client.gui.GuiRefineryUnit.PANEL, u::addViewer, u::removeViewer, b -> {});
        }
        if (id == CABINET && te instanceof com.jambonbeurre78.mdg.power.PowerCabinetTile) {
            com.jambonbeurre78.mdg.power.PowerCabinetTile c = (com.jambonbeurre78.mdg.power.PowerCabinetTile) te;
            return new com.jambonbeurre78.mdg.menu.ContainerViewer(player.inventory, te, com.jambonbeurre78.mdg.power.PowerCabinetTile.GUI_PANEL, c::addViewer, c::removeViewer, c::button);
        }
        return null;
    }
}
