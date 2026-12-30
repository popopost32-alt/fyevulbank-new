package cars.fyevul;

import java.util.List;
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
    static final TrackedData<String> TRAILER_MAT = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.STRING);
    static final TrackedData<Float> FUEL = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Float> TRAILER_YAW = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Float> SPEED = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Byte> FLAGS = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.BYTE);

    static final int ENGINE = 1, HEAD = 2, WIPERS = 4, LEFT = 8, RIGHT = 16;
    /** Команды с клавиш. */
    static final int CMD_ENGINE = 0, CMD_HEAD = 1, CMD_WIPERS = 2, CMD_LEFT = 3, CMD_RIGHT = 4, CMD_HAZARD = 5, CMD_COUPLE = 6;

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
        Hulls.ALL.add(this);
    }

    @Override public void remove(RemovalReason reason) {
        Hulls.ALL.remove(this);
        super.remove(reason);
    }

    /** Габарит ванильной коробки маленький (внутри кузова); для прицеливания расширяем. */
    @Override public float getTargetingMargin() { return 1.2f; }

    @Override protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(MODEL, "zhiguli9");
        builder.add(TRAILER, "");
        builder.add(MAT, "steel");
        builder.add(TRAILER_MAT, "steel");
        builder.add(FUEL, 0f);
        builder.add(TRAILER_YAW, 0f);
        builder.add(TFLUID, "");
        builder.add(TLITERS, 0);
        builder.add(SPEED, 0f);
        builder.add(FLAGS, (byte) 0);
    }

    Models.Model model() { return Models.model(dataTracker.get(MODEL)); }

    static final TrackedData<String> TFLUID = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.STRING);
    static final TrackedData<Integer> TLITERS = DataTracker.registerData(CarEntity.class, TrackedDataHandlerRegistry.INTEGER);

    // ---- цистерна-прицеп на седле: методы для шланга из ФьевулНефти (ищутся по имени) ----

    String fuelFluid() { return dataTracker.get(TLITERS) > 0 ? dataTracker.get(TFLUID) : ""; }

    int fuelAmount() { return dataTracker.get(TLITERS); }

    int fuelCapacity() { return Tanks.capacity(trailerId()); }

    int fuelAdd(String fluid, int liters) {
        int taken = Tanks.add(fuelCapacity(), fuelFluid(), fuelAmount(), fluid, liters);
        if (taken > 0) {
            dataTracker.set(TFLUID, fluid);
            dataTracker.set(TLITERS, fuelAmount() + taken);
        }
        return taken;
    }

    void setTank(String fluid, int liters) {
        dataTracker.set(TFLUID, fluid);
        dataTracker.set(TLITERS, Math.max(0, liters));
    }

    int fuelRemove(int liters) {
        int taken = Math.min(liters, fuelAmount());
        dataTracker.set(TLITERS, fuelAmount() - taken);
        return taken;
    }

    Vec3d fuelPoint() {
        Vec3d saddle = saddle();
        double ty = Math.toRadians(st.trailerYaw);
        return new Vec3d(saddle.x + Math.sin(ty) * Tanks.VALVE_BACK, getY() + Tanks.VALVE_HEIGHT,
            saddle.z - Math.cos(ty) * Tanks.VALVE_BACK);
    }

    String trailerId() { return dataTracker.get(TRAILER); }

    String material() { return dataTracker.get(MAT); }

    String trailerMaterial() { return dataTracker.get(TRAILER_MAT); }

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
        dataTracker.set(TRAILER_MAT, material);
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
        ItemStack stack = Parts.car(model, trailerId().isEmpty() ? null : Models.trailer(trailerId()), material(), carId,
            Math.round(fuel()));
        Parts.putFluid(stack, fuelFluid(), fuelAmount());
        return stack;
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

    /**
     * Ведёт машину клиент водителя, а сервер, получив её положение, пробует «подвинуть» ванильную коробку и при
     * малейшем расхождении откатывает машину назад (отсюда рывки на ступенях). Здесь двигаем без столкновений:
     * все столкновения уже посчитаны по габаритам в {@code drive}.
     */
    @Override public void move(MovementType type, Vec3d movement) {
        if (type == MovementType.PLAYER) setPosition(getPos().add(movement));
    }

    @Override public boolean isCollidable() { return false; }

    @Override protected boolean canAddPassenger(Entity passenger) { return getPassengerList().size() < 2; }

    @Override public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof PlayerEntity player ? player : null;
    }

    @Override public ActionResult interact(PlayerEntity player, Hand hand) {
        ItemStack held = player.getStackInHand(hand);
        if (!trailerId().isEmpty() && Fuels.hose(player, hand, this)) return ActionResult.SUCCESS;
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

    // ---- сцепка ----

    /** Седло тягача в мире. */
    private Vec3d saddle() {
        double yaw = Math.toRadians(getYaw());
        return new Vec3d(getX() - Math.sin(yaw) * CarModels.KINGPIN, getY(), getZ() + Math.cos(yaw) * CarModels.KINGPIN);
    }

    /** Отдельный прицеп, шкворень которого сейчас над седлом: можно цеплять. Только для тягача без прицепа. */
    TrailerEntity couplable() {
        if (!model().truck() || !trailerId().isEmpty() || Math.abs(st.speed) > 0.12) return null;
        Vec3d saddle = saddle();
        TrailerEntity best = null;
        double bestDist = 1.0;
        for (Entity other : Hulls.ALL) {
            if (!(other instanceof TrailerEntity t) || !Hulls.live(t) || t.getWorld() != getWorld()) continue;
            Vec3d pin = t.kingpin();
            double dist = Math.hypot(pin.x - saddle.x, pin.z - saddle.z);
            if (dist < bestDist && Math.abs(pin.y - saddle.y) < 1.0
                && Math.abs(CarPhysics.wrap(t.getYaw() - getYaw())) < 35) {
                best = t;
                bestDist = dist;
            }
        }
        return best;
    }

    /** Прицеп стоит на седле и тягач почти остановился. */
    boolean uncouplable() {
        return model().truck() && !trailerId().isEmpty() && Math.abs(st.speed) < 0.05
            && Math.abs(CarPhysics.wrap(st.yaw - st.trailerYaw)) < 25;
    }

    private void couple(PlayerEntity player) {
        TrailerEntity trailer = couplable();
        if (trailer == null) {
            say(player, "§eПодъедьте задним ходом так, чтобы шкворень прицепа оказался над седлом");
            return;
        }
        dataTracker.set(TRAILER, trailer.kind());
        dataTracker.set(TRAILER_MAT, trailer.material());
        dataTracker.set(TFLUID, trailer.fuelFluid());
        dataTracker.set(TLITERS, trailer.fuelAmount());
        setTrailerYaw(trailer.getYaw());
        trailer.discard();
        playSound(SoundEvents.BLOCK_ANVIL_PLACE, 0.6f, 0.7f);
        say(player, "Прицеп прицеплен");
    }

    private void uncouple(PlayerEntity player) {
        if (!uncouplable()) {
            say(player, "§eОстановитесь и выровняйте прицеп, чтобы отцепить");
            return;
        }
        TrailerEntity trailer = Cars.TRAILER_TYPE.create(getWorld());
        if (trailer == null) return;
        Vec3d saddle = saddle();
        double ty = Math.toRadians(st.trailerYaw);
        double cx = saddle.x + Math.sin(ty) * TrailerEntity.OFFSET, cz = saddle.z - Math.cos(ty) * TrailerEntity.OFFSET;
        trailer.refreshPositionAndAngles(cx, getY(), cz, st.trailerYaw, 0);
        trailer.setup(trailerId(), trailerMaterial(), st.trailerYaw);
        trailer.setFluid(fuelFluid(), fuelAmount());
        getWorld().spawnEntity(trailer);
        dataTracker.set(TRAILER, "");
        dataTracker.set(TLITERS, 0);
        playSound(SoundEvents.BLOCK_ANVIL_PLACE, 0.6f, 0.5f);
        say(player, "Прицеп отцеплен");
    }

    /** Переключение передачи в механике (вызывает клиент водителя). */
    void shiftGear(int delta) {
        Perf.Drive drive = Perf.of(model());
        Perf.State box = st.box;
        int next = Math.max(-1, Math.min(drive.gears, box.gear + delta));
        if (next == box.gear) return;
        box.gear = next;
        box.shift = next >= 1 ? Perf.SHIFT_MANUAL : 0;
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
            case CMD_COUPLE -> {
                if (!trailerId().isEmpty()) uncouple(player);
                else couple(player);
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

    /** Место в системе машины: x влево, y вверх, z вперёд (ноги сидящего на уровне пола, бёдра на подушке). */
    Vec3d seat(int index) {
        CarModels.Spec spec = CarModels.spec(model());
        return new Vec3d(index == 0 ? 0.6 : -0.6, spec.seatY, spec.seatZ);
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

    /** Только для проверок: газ и руль, когда за рулём никого нет. */
    float testForward, testSide;

    /** Только для проверок: завести мотор без ключа. */
    void testEngine() { setBit(ENGINE, true); }

    /** Скорость падения (блоков в тик), когда машина не стоит на опоре. */
    private double fall;

    private void drive(Models.Model model) {
        LivingEntity driver = getControllingPassenger();
        float forward = 0, side = 0;
        if (driver != null) {
            forward = driver.forwardSpeed;
            side = driver.sidewaysSpeed;
        } else {
            forward = testForward;
            side = testSide;
        }
        float oldYaw = getYaw(), oldTrailer = st.trailerYaw;
        double ox = getX(), oy = getY(), oz = getZ();
        st.yaw = oldYaw;
        CarPhysics.step(st, Perf.of(model), forward, side, engineOn(), getWorld().isClient && Gearbox.manual,
            !trailerId().isEmpty(), model.truck());
        float newYaw = st.yaw, newTrailer = st.trailerYaw;
        double yawRad = Math.toRadians(newYaw);
        double dx = -Math.sin(yawRad) * st.speed, dz = Math.cos(yawRad) * st.speed;
        String trailer = trailerId();

        // Все позы, которые пробуем по очереди: как хотели, без поворота, скольжение вдоль стены.
        double[][] tries = {{ox + dx, oz + dz, newYaw, newTrailer}, {ox + dx, oz + dz, oldYaw, oldTrailer},
            {ox + dx, oz, oldYaw, oldTrailer}, {ox, oz + dz, oldYaw, oldTrailer}};
        List<Hulls.Hull> now = Hulls.of(model, trailer, ox, oz, oldYaw, oldTrailer);
        Box region = Hulls.area(now, oy);
        for (double[] t : tries) region = region.union(Hulls.area(Hulls.of(model, trailer, t[0], t[1], t[2], t[3]), oy));
        Hulls.Scene scene = Hulls.Scene.around(this, region);
        boolean stuck = !scene.free(now, oy);
        double[] chosen = null;
        double ny = oy;
        boolean grounded = false;
        double newFall = fall;
        int index = 0;
        for (double[] t : tries) {
            index++;
            List<Hulls.Hull> hulls = Hulls.of(model, trailer, t[0], t[1], t[2], t[3]);
            double ground = scene.ground(hulls, oy);
            double y = oy, f = fall;
            boolean on;
            if (ground > Double.NEGATIVE_INFINITY && ground >= oy - 0.02) {
                y = ground;
                f = 0;
                on = true;
            } else {
                f = (f - 0.08) * 0.98;
                y = Math.max(ground, oy + f);
                on = y <= ground;
                if (on) f = 0;
            }
            if (stuck || scene.free(hulls, y)) {
                chosen = t;
                ny = y;
                grounded = on;
                newFall = f;
                break;
            }
        }
        if (chosen == null) {
            // упёрлись: стоим на месте, только падаем, если опоры нет
            List<Hulls.Hull> hulls = now;
            double ground = scene.ground(hulls, oy);
            double y = oy;
            if (ground > Double.NEGATIVE_INFINITY && ground >= oy - 0.02) {
                y = Math.max(ground, oy);
                newFall = 0;
                grounded = true;
            } else {
                newFall = (fall - 0.08) * 0.98;
                y = Math.max(ground, oy + newFall);
                grounded = y <= ground;
            }
            chosen = new double[] {ox, oz, oldYaw, oldTrailer};
            ny = y;
            st.speed *= 0.3;
        } else if (index > 1) {
            st.speed *= index == 2 ? 0.5 : 0.85;
        }
        fall = newFall;
        st.yaw = (float) chosen[2];
        st.trailerYaw = (float) chosen[3];
        setYaw(st.yaw);
        setPosition(chosen[0], ny, chosen[1]);
        setVelocity(chosen[0] - ox, ny - oy, chosen[1] - oz);
        setOnGround(grounded);
        fallDistance = 0;
        horizontalCollision = index > 1 || chosen[0] == ox && chosen[1] == oz && Math.abs(st.speed) > 0.01;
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
        dataTracker.set(TRAILER_MAT, nbt.contains("tmat") ? nbt.getString("tmat") : material());
        dataTracker.set(FUEL, nbt.getFloat("fuel"));
        dataTracker.set(TFLUID, nbt.getString("tfluid"));
        dataTracker.set(TLITERS, nbt.getInt("tliters"));
        if (nbt.containsUuid("car")) carId = nbt.getUuid("car");
        float ty = nbt.contains("ty") ? nbt.getFloat("ty") : getYaw();
        st.trailerYaw = ty;
        dataTracker.set(TRAILER_YAW, ty);
    }

    @Override protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putString("model", dataTracker.get(MODEL));
        nbt.putString("trailer", trailerId());
        nbt.putString("mat", material());
        nbt.putString("tmat", trailerMaterial());
        nbt.putFloat("fuel", fuel());
        nbt.putString("tfluid", dataTracker.get(TFLUID));
        nbt.putInt("tliters", dataTracker.get(TLITERS));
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
