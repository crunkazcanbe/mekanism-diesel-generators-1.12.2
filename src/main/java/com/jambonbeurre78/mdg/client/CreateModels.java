package com.jambonbeurre78.mdg.client;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.compat.create.CreateCompat;
import com.jambonbeurre78.mdg.compat.create.KineticBlock;
import com.jambonbeurre78.mdg.compat.create.SmallMotorBlock;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.StateMapperBase;
import net.minecraftforge.client.model.ModelLoader;

/** state mappers for the Create integration blocks (motors keep the original's "skin" variants: paint 0). New in the 1.12.2 port. */
final class CreateModels {
    private CreateModels() {}

    static void register() {
        for (Block b : CreateCompat.WITH_ITEMS) {
            if (!(b instanceof SmallMotorBlock) || ((SmallMotorBlock) b).generator) continue;
            ModelLoader.setCustomStateMapper(b, new StateMapperBase() {
                @Override
                protected ModelResourceLocation getModelResourceLocation(IBlockState s) {
                    return new ModelResourceLocation(b.getRegistryName(), "facing=" + s.getValue(KineticBlock.FACING).getName() + ",skin=0");
                }
            });
        }
    }
}
