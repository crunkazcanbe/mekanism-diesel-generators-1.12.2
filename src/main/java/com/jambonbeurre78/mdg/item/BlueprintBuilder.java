package com.jambonbeurre78.mdg.item;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.MachineData;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.Multiblock;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.*;

/** Builds a projected machine a few blocks a tick. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
@Mod.EventBusSubscriber(modid = MDG.MODID)
public final class BlueprintBuilder {
    public static final int PER_TICK = 4;
    private static final Map<UUID, Job> JOBS = new HashMap<>();

    private BlueprintBuilder() {}

    public static void start(EntityPlayer player, MachineType type, BlueprintItem.Anchor anchor, EnumHand hand) {
        if (player.world.isRemote) return;
        JOBS.put(player.getUniqueID(), new Job(player, type, anchor, hand, BlueprintItem.cellsInOrder(type)));
        player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.building",
                new TextComponentTranslation("machine.mekanismdieselgenerators." + type.id())), true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || JOBS.isEmpty()) return;
        Iterator<Job> it = JOBS.values().iterator();
        while (it.hasNext()) {
            Job job = it.next();
            EntityPlayer p = job.player;
            if (p.isDead || !(p.world instanceof WorldServer) || p.getDistanceSq(job.anchor.origin) > 48 * 48) {
                it.remove();
                continue;
            }
            WorldServer world = (WorldServer) p.world;
            int done = 0;
            while (done < PER_TICK && !job.todo.isEmpty()) {
                MachineData.Cell c = job.todo.poll();
                switch (BlueprintItem.placeCell(world, p, job.anchor, c)) {
                    case PLACED: {
                        job.placed++;
                        done++;
                        BlockPos pos = Multiblock.toWorld(job.anchor.origin, job.anchor.facing, c.local);
                        world.playSound(null, pos, SoundEvents.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 0.5f, 0.9f + world.rand.nextFloat() * 0.2f);
                        world.spawnParticle(EnumParticleTypes.CRIT_MAGIC, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.02);
                        break;
                    }
                    case MISSING:
                        job.missing.merge(c.symbol, 1, Integer::sum);
                        break;
                    case BLOCKED:
                        job.blocked++;
                        break;
                    default:
                        break;
                }
            }
            if (job.todo.isEmpty()) {
                it.remove();
                ItemStack held = p.getHeldItem(job.hand);
                BlueprintItem.finish(world, p, job.type, job.anchor, held.getItem() instanceof BlueprintItem ? held : null, job.placed, job.missing, job.blocked);
            }
        }
    }

    private static final class Job {
        final EntityPlayer player;
        final MachineType type;
        final BlueprintItem.Anchor anchor;
        final EnumHand hand;
        final ArrayDeque<MachineData.Cell> todo;
        final Map<Character, Integer> missing = new TreeMap<>();
        int placed, blocked;

        Job(EntityPlayer player, MachineType type, BlueprintItem.Anchor anchor, EnumHand hand, List<MachineData.Cell> cells) {
            this.player = player;
            this.type = type;
            this.anchor = anchor;
            this.hand = hand;
            this.todo = new ArrayDeque<>(cells);
        }
    }
}
