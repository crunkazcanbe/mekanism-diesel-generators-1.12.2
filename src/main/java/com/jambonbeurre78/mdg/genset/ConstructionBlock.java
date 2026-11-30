package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;

/**
 * A construction block of a genset (one per pattern symbol). Build the pattern, then form it with the wrench.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class ConstructionBlock extends Block {
    public final char symbol;

    public ConstructionBlock(char symbol, String name) {
        super(Material.IRON);
        this.symbol = symbol;
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(4f);
        setResistance(8f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setCreativeTab(ModTab.INSTANCE);
    }
}
