package cars.fyevul;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Прицеп, поставленный на землю отдельно от тягача: твёрдый, стоит на месте, убирается Shift + ПКМ. */
final class TrailerEntity extends Entity {
    static final TrackedData<String> KIND = DataTracker.registerData(TrailerEntity.class, TrackedDataHandlerRegistry.STRING);
    static final TrackedData<String> MAT = DataTracker.registerData(TrailerEntity.class, TrackedDataHandlerRegistry.STRING);

    static final TrackedData<String> FLUID = DataTracker.registerData(TrailerEntity.class, TrackedDataHandlerRegistry.STRING);
    static final TrackedData<Integer> LITERS = DataTracker.registerData(TrailerEntity.class, TrackedDataHandlerRegistry.INTEGER);

    /** Центр сущности лежит посередине прицепа: модель прицепа (начало — шкворень) сдвинута вперёд на столько. */
    static final double OFFSET = 4.3;

    private double fall;

    TrailerEntity(EntityType<?> type, World world) {
        super(type, world);
        Hulls.ALL.add(this);
    }

    @Override public void remove(RemovalReason reason) {
        Hulls.ALL.remove(this);
        super.remove(reason);
    }

    @Override protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(KIND, "tent");
        builder.add(MAT, "steel");
        builder.add(FLUID, "");
        builder.add(LITERS, 0);
    }

    // ---- цистерна: этот набор методов использует шланг из ФьевулНефти (по имени, через рефлексию) ----

    String fuelFluid() { return dataTracker.get(LITERS) > 0 ? dataTracker.get(FLUID) : ""; }

    int fuelAmount() { return dataTracker.get(LITERS); }

    int fuelCapacity() { return Tanks.capacity(kind()); }

    int fuelAdd(String fluid, int liters) {
        int taken = Tanks.add(fuelCapacity(), fuelFluid(), fuelAmount(), fluid, liters);
        if (taken > 0) {
            dataTracker.set(FLUID, fluid);
            dataTracker.set(LITERS, fuelAmount() + taken);
        }
        return taken;
    }

    int fuelRemove(int liters) {
        int taken = Math.min(liters, fuelAmount());
        dataTracker.set(LITERS, fuelAmount() - taken);
        return taken;
    }

    /** Заливной кран сзади прицепа. */
    Vec3d fuelPoint() {
        double yaw = Math.toRadians(getYaw());
        double back = Tanks.VALVE_BACK - OFFSET;
        return new Vec3d(getX() + Math.sin(yaw) * back, getY() + Tanks.VALVE_HEIGHT, getZ() - Math.cos(yaw) * back);
    }

    void setFluid(String fluid, int liters) {
        dataTracker.set(FLUID, fluid);
        dataTracker.set(LITERS, Math.max(0, liters));
    }

    String kind() { return dataTracker.get(KIND); }

    String material() { return dataTracker.get(MAT); }

    void setup(String kind, String material, float yaw) {
        dataTracker.set(KIND, kind);
        dataTracker.set(MAT, material);
        setYaw(yaw);
        prevYaw = yaw;
    }

    /** Где у прицепа шкворень (точка, которой он садится на седло). */
    Vec3d kingpin() {
        double yaw = Math.toRadians(getYaw());
        return new Vec3d(getX() - Math.sin(yaw) * OFFSET, getY(), getZ() + Math.cos(yaw) * OFFSET);
    }

    @Override public float getTargetingMargin() { return 4.0f; }

    @Override public boolean canHit() { return !isRemoved(); }

    @Override public boolean isCollidable() { return false; }

    @Override public boolean isPushable() { return false; }

    @Override public ActionResult interact(PlayerEntity player, Hand hand) {
        if (Fuels.hose(player, hand, this)) return ActionResult.SUCCESS;
        if (player.isSneaking()) {
            if (!getWorld().isClient) {
                ItemStack item = Parts.trailer(Models.trailer(kind()), material());
                Parts.putFluid(item, fuelFluid(), fuelAmount());
                player.getInventory().offerOrDrop(item);
                discard();
            }
            return ActionResult.SUCCESS;
        }
        if (!getWorld().isClient) player.sendMessage(Text.literal("§7Shift + ПКМ — убрать прицеп"), true);
        return ActionResult.SUCCESS;
    }

    @Override public boolean damage(DamageSource source, float amount) {
        if (!getWorld().isClient && !isRemoved() && source.getAttacker() instanceof PlayerEntity player
            && player.isCreative()) {
            discard();
            return true;
        }
        return false;
    }

    @Override public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        // не висит в воздухе, если убрали опору
        if (!isOnGround()) {
            fall = Math.min(1.0, fall + 0.04);
            move(MovementType.SELF, new Vec3d(0, -fall, 0));
        } else {
            fall = 0;
        }
    }

    @Override protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("kind")) dataTracker.set(KIND, nbt.getString("kind"));
        dataTracker.set(MAT, nbt.contains("mat") ? nbt.getString("mat") : "steel");
        dataTracker.set(FLUID, nbt.getString("fluid"));
        dataTracker.set(LITERS, nbt.getInt("liters"));
    }

    @Override protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putString("kind", kind());
        nbt.putString("mat", material());
        nbt.putString("fluid", dataTracker.get(FLUID));
        nbt.putInt("liters", dataTracker.get(LITERS));
    }
}
