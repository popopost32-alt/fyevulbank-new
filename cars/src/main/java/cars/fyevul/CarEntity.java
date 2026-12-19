package cars.fyevul;

import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Машина в мире: легковая или грузовик с прицепом. Едет по данным водителя, топливо считает сервер. */
final class CarEntity extends Entity {
    static final TrackedData<String> MODEL = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.STRING);
    static final TrackedData<String> TRAILER = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.STRING);
    static final TrackedData<String> MAT = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.STRING);
    static final TrackedData<Float> FUEL = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Float> TRAILER_YAW = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Float> SPEED = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Byte> FLAGS = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.BYTE);

    static final int ENGINE = 1, HEAD = 2, WIPERS = 4, LEFT = 8, RIGHT = 16;
    /** Команды с клавиш. */
    static final int CMD_ENGINE = 0, CMD_HEAD = 1, CMD_WIPERS = 2, CMD_LEFT = 3, CMD_RIGHT = 4, CMD_HAZARD = 5;

    final CarPhysics.State st = new CarPhysics.State();
    UUID carId = UUID.randomUUID();
    private Vec3d lastPos;
    private boolean started;
    private int empty;
    private double lastSigned, fuelReal;

    // Только для рисования
    float spin, prevSpin, steer, prevSteer, wiper, prevWiper, visTrailer, prevVisTrailer;
    double visSpeed;
    boolean braking;
    private float lastYaw;

    CarEntity(EntityType<?> type, World world) {
        super(type, world);
    }

    @Override protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(MODEL, "zhiguli9");
        builder.add(TRAILER, "");
        builder.add(MAT, "steel");
        builder.add(FUEL, 0f);
        builder.add(TRAILER_YAW, 0f);
        builder.add(SPEED, 0f);
        builder.add(FLAGS, (byte) 0);
    }

    Models.Model model() { return Models.model(dataTracker.get(MODEL)); }

    String trailerId() { return dataTracker.get(TRAILER); }

    String material() { return dataTracker.get(MAT); }

    float fuel() { return dataTracker.get(FUEL); }

    int flags() { return dataTracker.get(FLAGS); }

    boolean flag(int bit) { return (flags() & bit) != 0; }

    boolean engineOn() { return flag(ENGINE); }

    private void setBit(int bit, boolean on) {
        int now = flags();
        dataTracker.set(FLAGS, (byte) (on ? now | bit : now & ~bit));
    }

    /** Заполняет машину из предмета (или из значений по умолчанию). */
    void setup(Models.Model model, String trailer, String material, UUID id, float fuel, float yaw) {
        dataTracker.set(MODEL, model.id());
        dataTracker.set(TRAILER, trailer);
        dataTracker.set(MAT, material);
        dataTracker.set(FUEL, fuel);
        carId = id;
        setYaw(yaw);
        prevYaw = yaw;
        st.yaw = yaw;
        st.trailerYaw = yaw;
        dataTracker.set(TRAILER_YAW, yaw);
        started = true;
    }

    /** Для проверок: задать излом прицепа. */
    void setTrailerYaw(float value) {
        st.trailerYaw = value;
        dataTracker.set(TRAILER_YAW, value);
    }

    ItemStack asItem() {
        Models.Model model = model();
        return Parts.car(model, trailerId().isEmpty() ? null : Models.trailer(trailerId()), material(), carId,
            Math.round(fuel()));
    }

    boolean hasKey(PlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (Cars.isKey(stack) && Parts.data(stack).containsUuid("car")
                && Parts.data(stack).getUuid("car").equals(carId)) return true;
        }
        return false;
    }

    // ---- посадка, заправка, команды ----

    /** Низкие ступени (рельсы, плиты) машина берёт сама, без подпрыгивания. */
    @Override public float getStepHeight() { return 0.6f; }

    @Override public boolean canHit() { return !isRemoved(); }

    @Override public boolean isCollidable() { return false; }

    @Override protected boolean canAddPassenger(Entity passenger) { return getPassengerList().size() < 2; }

    @Override public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof PlayerEntity player ? player : null;
    }

    @Override public ActionResult interact(PlayerEntity player, Hand hand) {
        ItemStack held = player.getStackInHand(hand);
        if (player.isSneaking()) {
            if (!getWorld().isClient) {
                if (hasPassengers()) say(player, "§eВ машине кто-то сидит");
                else if (!hasKey(player)) say(player, "§eЧтобы убрать машину, нужен её ключ");
                else {
                    player.getInventory().offerOrDrop(asItem());
                    discard();
                }
            }
            return ActionResult.SUCCESS;
        }
        if (Cars.isFuelHolder(held)) {
            if (!getWorld().isClient) refuel(player, held);
            return ActionResult.SUCCESS;
        }
        if (!getWorld().isClient && !player.startRiding(this)) say(player, "§eМест нет");
        return ActionResult.SUCCESS;
    }

    /** Из канистры или пистолета колонки в бак. */
    int refuel(PlayerEntity player, ItemStack source) {
        Models.Model model = model();
        int room = (int) Math.floor(model.tank() - fuel());
        if (room <= 0) {
            say(player, "§eБак полный");
            return 0;
        }
        int moved = Fuels.take(getWorld(), source, model.fluid(), room);
        if (moved <= 0) {
            say(player, "§eНужно топливо: " + (model.fluid().equals("DIESEL") ? "дизель" : "бензин"));
            return 0;
        }
        dataTracker.set(FUEL, fuel() + moved);
        playSound(SoundEvents.ITEM_BUCKET_EMPTY, 1, 1.1f);
        say(player, "Заправлено " + moved + " л. В баке " + Math.round(fuel()) + " / " + model.tank() + " л");
        return moved;
    }

    private static void say(PlayerEntity player, String text) { player.sendMessage(Text.literal(text), true); }

    void command(PlayerEntity player, int cmd) {
        if (getWorld().isClient || getControllingPassenger() != player) return;
        switch (cmd) {
            case CMD_ENGINE -> {
                if (engineOn()) {
                    setBit(ENGINE, false);
                    playSound(SoundEvents.BLOCK_PISTON_CONTRACT, 0.8f, 0.6f);
                    say(player, "Двигатель заглушен");
                } else if (!hasKey(player)) {
                    say(player, "§eНужен ключ зажигания от этой машины");
                } else if (fuel() <= 0) {
                    say(player, "§eБак пустой");
                } else {
                    setBit(ENGINE, true);
                    playSound(SoundEvents.BLOCK_PISTON_EXTEND, 0.8f, 0.6f);
                    say(player, "Двигатель заведён");
                }
            }
            case CMD_HEAD -> setBit(HEAD, !flag(HEAD));
            case CMD_WIPERS -> setBit(WIPERS, !flag(WIPERS));
            case CMD_LEFT -> {
                boolean on = flag(LEFT) && !flag(RIGHT);
                setBit(LEFT, !on);
                setBit(RIGHT, false);
            }
            case CMD_RIGHT -> {
                boolean on = flag(RIGHT) && !flag(LEFT);
                setBit(RIGHT, !on);
                setBit(LEFT, false);
            }
            case CMD_HAZARD -> {
                boolean on = flag(LEFT) && flag(RIGHT);
                setBit(LEFT, !on);
                setBit(RIGHT, !on);
            }
            default -> {}
        }
    }

    @Override public boolean damage(DamageSource source, float amount) {
        if (!getWorld().isClient && !isRemoved() && source.getAttacker() instanceof PlayerEntity player
            && player.isCreative()) {
            discard();
            return true;
        }
        return false;
    }

    // ---- места и выход ----

    /** Место в системе машины: x влево, y вверх, z вперёд. */
    Vec3d seat(int index) {
        boolean truck = model().truck();
        double x = index == 0 ? 0.6 : -0.6;
        // у низких машин посадка ниже, чтобы голова не торчала из крыши
        double drop = truck ? 0 : Math.max(0, 1.92 - CarStyles.of(model()).roof) * 0.7;
        return truck ? new Vec3d(x, 1.25, 1.3) : new Vec3d(x, 0.1 - drop, 0.25);
    }

    Vec3d toWorld(Vec3d local) {
        double yaw = Math.toRadians(getYaw());
        double cos = Math.cos(yaw), sin = Math.sin(yaw);
        return new Vec3d(getX() + cos * local.x - sin * local.z, getY() + local.y, getZ() + sin * local.x + cos * local.z);
    }

    @Override protected void updatePassengerPosition(Entity passenger, Entity.PositionUpdater positionUpdater) {
        if (!hasPassenger(passenger)) return;
        Vec3d at = toWorld(seat(Math.max(0, getPassengerList().indexOf(passenger))));
        positionUpdater.accept(passenger, at.x, at.y, at.z);
    }

    @Override public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        return toWorld(new Vec3d(passenger == getFirstPassenger() ? 2.3 : -2.3, 0, 0.2));
    }

    // ---- движение ----

    @Override public void tick() {
        super.tick();
        World world = getWorld();
        Models.Model model = model();
        if (!started) {
            started = true;
            st.yaw = getYaw();
            st.trailerYaw = world.isClient ? dataTracker.get(TRAILER_YAW) : getYaw();
        }
        boolean authority = isLogicalSideForUpdatingMovement();
        if (authority) {
            drive(model);
        } else {
            setVelocity(Vec3d.ZERO);
            st.yaw = getYaw();
        }
        Vec3d now = getPos();
        double signed = 0, dist = 0;
        if (lastPos != null) {
            Vec3d moved = now.subtract(lastPos);
            double yaw = Math.toRadians(getYaw());
            signed = moved.x * -Math.sin(yaw) + moved.z * Math.cos(yaw);
            dist = Math.hypot(moved.x, moved.z);
        }
        lastPos = now;
        if (!authority) st.speed += (signed - st.speed) * 0.5;
        if (world.isClient) clientTick(authority, model, signed);
        else serverTick(authority, model, signed, dist);
    }

    private void drive(Models.Model model) {
        LivingEntity driver = getControllingPassenger();
        float forward = 0, side = 0;
        if (driver != null) {
            forward = driver.forwardSpeed;
            side = driver.sidewaysSpeed;
        }
        st.yaw = getYaw();
        CarPhysics.step(st, forward, side, engineOn(), model.top(), model.truck());
        setYaw(st.yaw);
        double yaw = Math.toRadians(st.yaw);
        double vy = isOnGround() ? -0.1 : getVelocity().y - 0.08;
        Vec3d want = new Vec3d(-Math.sin(yaw) * st.speed, vy, Math.cos(yaw) * st.speed);
        setVelocity(want);
        move(MovementType.SELF, want);
        if (horizontalCollision) {
            Box up = getBoundingBox().offset(want.x, 1.0, want.z);
            if (isOnGround() && Math.abs(st.speed) > 0.02 && getWorld().isSpaceEmpty(this, up)) {
                setPosition(getX() + want.x, getY() + 1.0, getZ() + want.z);
            } else {
                st.speed *= 0.3;
            }
        }
    }

    private void serverTick(boolean authority, Models.Model model, double signed, double dist) {
        if (!authority && model.truck()) CarPhysics.trailer(st);
        if (model.truck() && Math.abs(st.trailerYaw - dataTracker.get(TRAILER_YAW)) > 0.15) {
            dataTracker.set(TRAILER_YAW, st.trailerYaw);
        }
        if (Math.abs(signed - lastSigned) > 0.01 || (signed == 0) != (lastSigned == 0)) {
            lastSigned = signed;
            dataTracker.set(SPEED, (float) signed);
        }
        if (Math.abs(fuelReal - fuel()) > 0.5) fuelReal = fuel(); // заправили или поставили из предмета
        if (engineOn()) {
            fuelReal -= (model.truck() ? 0.03 : 0.008) * dist + (model.truck() ? 0.001 : 0.0005);
            if (fuelReal <= 0) {
                fuelReal = 0;
                setBit(ENGINE, false);
                if (getControllingPassenger() instanceof PlayerEntity player) say(player, "§cТопливо кончилось");
            }
            if (Math.abs(fuelReal - fuel()) > 0.004) dataTracker.set(FUEL, (float) fuelReal);
        }
        if (hasPassengers()) {
            empty = 0;
        } else if (++empty > 100 && flags() != 0) {
            dataTracker.set(FLAGS, (byte) 0);
        }
        if ((flag(LEFT) || flag(RIGHT)) && age % 10 == 0) playSound(SoundEvents.BLOCK_COMPARATOR_CLICK, 0.3f, 1.4f);
        if (engineOn() && Math.abs(signed) > 0.05 && age % 6 == 0) {
            playSound(SoundEvents.ENTITY_MINECART_INSIDE, 0.15f, (float) (0.5 + Math.abs(signed)));
        }
    }

    private void clientTick(boolean authority, Models.Model model, double signed) {
        double speed = authority ? st.speed : dataTracker.get(SPEED);
        braking = engineOn() && visSpeed - speed > 0.012;
        visSpeed = speed;
        prevSpin = spin;
        spin += (float) (speed / 0.5);
        prevSteer = steer;
        float turn = MathHelperLite.wrap(getYaw() - lastYaw);
        lastYaw = getYaw();
        float target = Math.abs(speed) > 0.03 ? Math.max(-1, Math.min(1, (float) (-turn / (3.0 * Math.max(0.25, Math.abs(speed)))))) : 0;
        if (speed < 0) target = -target;
        steer += (target - steer) * 0.4f;
        prevWiper = wiper;
        if (flag(WIPERS)) wiper += 0.12f;
        else if (wiper % (float) (Math.PI * 2) > 0.05f) wiper += 0.12f;
        else wiper = 0;
        prevVisTrailer = visTrailer;
        if (model.truck()) {
            if (!authority) st.trailerYaw += (dataTracker.get(TRAILER_YAW) - st.trailerYaw) * 0.3f;
            visTrailer = st.trailerYaw;
        }
    }

    @Override protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("model")) dataTracker.set(MODEL, nbt.getString("model"));
        dataTracker.set(TRAILER, nbt.getString("trailer"));
        dataTracker.set(MAT, nbt.contains("mat") ? nbt.getString("mat") : "steel");
        dataTracker.set(FUEL, nbt.getFloat("fuel"));
        if (nbt.containsUuid("car")) carId = nbt.getUuid("car");
        float ty = nbt.contains("ty") ? nbt.getFloat("ty") : getYaw();
        st.trailerYaw = ty;
        dataTracker.set(TRAILER_YAW, ty);
    }

    @Override protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putString("model", dataTracker.get(MODEL));
        nbt.putString("trailer", trailerId());
        nbt.putString("mat", material());
        nbt.putFloat("fuel", fuel());
        nbt.putUuid("car", carId);
        nbt.putFloat("ty", st.trailerYaw);
    }

    /** Мелкая замена MathHelper.wrapDegrees без лишних импортов. */
    static final class MathHelperLite {
        static float wrap(float degrees) {
            float d = degrees % 360;
            if (d >= 180) d -= 360;
            if (d < -180) d += 360;
            return d;
        }
    }
}
