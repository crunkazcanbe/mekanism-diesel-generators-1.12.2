package nl.melonstudios.create.entity;

import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import nl.melonstudios.create.kinetics.contraption.Contraption;

/** compile-only stub of Create Legacy+'s train entity (the members MDG reads) */
public abstract class EntityContraptionTrain extends Entity {
    public Contraption contraption;
    public double speed;
    public float theta;

    public EntityContraptionTrain(World world) { super(world); }
}
