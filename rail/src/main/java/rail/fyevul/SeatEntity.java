package rail.fyevul;

import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Невидимое место: игрок «едет» на нём сидя или лёжа. Пропадает, когда место пустеет. */
final class SeatEntity extends Entity {
    static final TrackedData<Boolean> LYING = DataTracker.registerData(SeatEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    UUID train;
    int index = -1;
    int lieTicks;
    Vec3d exit = Vec3d.ZERO;

    SeatEntity(EntityType<?> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    @Override protected void initDataTracker(DataTracker.Builder builder) { builder.add(LYING, false); }

    boolean lying() { return dataTracker.get(LYING); }

    void setLying(boolean on) { dataTracker.set(LYING, on); }


    @Override public void updatePassengerPosition(Entity passenger, Entity.PositionUpdater positionUpdater) {
        positionUpdater.accept(passenger, getX(), getY(), getZ());
    }

    @Override public Vec3d updatePassengerForDismount(LivingEntity passenger) { return exit; }

    @Override public boolean canHit() { return false; }

    @Override public boolean isCollidable() { return false; }

    @Override public boolean isAttackable() { return false; }

    @Override public boolean damage(DamageSource source, float amount) { return false; }

    @Override public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        if (!hasPassengers()) {
            if (age > 5) discard();
            return;
        }
        if (train != null && ((net.minecraft.server.world.ServerWorld) getWorld()).getEntity(train) == null) {
            removeAllPassengers();
            discard();
            return;
        }
        lieTicks = lying() ? lieTicks + 1 : 0;
        for (Entity r : getPassengerList()) {
            if (r instanceof LivingEntity le) { le.setBodyYaw(getYaw()); le.prevBodyYaw = getYaw(); }
        }
    }

    @Override protected void readCustomDataFromNbt(NbtCompound nbt) { discard(); }

    @Override protected void writeCustomDataToNbt(NbtCompound nbt) {}
}
