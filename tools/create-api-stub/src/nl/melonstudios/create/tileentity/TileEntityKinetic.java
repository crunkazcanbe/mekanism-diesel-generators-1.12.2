package nl.melonstudios.create.tileentity;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;

/** compile-time stub of Create Legacy+'s kinetic tile (real hierarchy: TileEntityOptimizedBase -> TileEntityCachedRenderBB -> TileEntity) */
public class TileEntityKinetic extends TileEntity implements ITickable {
    public Long networkID;
    public BlockPos source;
    public float speed;
    public boolean overstressed;
    public boolean updateSpeed;
    public float capacity, stress;
    public float lastCapacityProvided, lastStressApplied;

    @Override
    public final void update() {}
    public void tick() {}
    public void tickLazy() {}
    public void initialize() {}
    public void remove() {}
    public void sync() {}
    public void removeSource() {}
    public void attachKinetics() {}
    public void detachKinetics() {}
    public float getSpeed() { return 0; }
    public float getTheoreticalSpeed() { return 0; }
    public float getGeneratedSpeed() { return 0; }
    public boolean isSource() { return false; }
    public boolean hasSource() { return false; }
    public boolean hasNetwork() { return false; }
    public float calculateCapacity() { return 0; }
    public float calculateImpact() { return 0; }
    public void onSpeedChanged(float lastSpeed) {}
    public boolean isVirtual() { return false; }
}
