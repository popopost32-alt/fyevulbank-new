package rail.fyevul;

import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Вагон или локомотив, стоящий на пути. Положение — середина между крайними тележками,
 * курс и наклон — по хорде между ними. Маленький хитбокс в центре; кузов выбирается лучом (см. Rolling).
 */
final class TrainEntity extends Entity {
    static final TrackedData<String> MODEL = DataTracker.registerData(TrainEntity.class, TrackedDataHandlerRegistry.STRING);
    static final TrackedData<Integer> LIVERY = DataTracker.registerData(TrainEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** Свой цвет кузова и полосы (RGB), -1 — заводской. */
    static final TrackedData<Integer> MAIN = DataTracker.registerData(TrainEntity.class, TrackedDataHandlerRegistry.INTEGER);
    static final TrackedData<Integer> STRIPE = DataTracker.registerData(TrainEntity.class, TrackedDataHandlerRegistry.INTEGER);

    /** Биты открытых дверей: 0–3 боковые, 4–5 торцевые. */
    static final TrackedData<Integer> DOORS = DataTracker.registerData(TrainEntity.class, TrackedDataHandlerRegistry.INTEGER);

    /** Анимация дверей на клиенте (0 закрыта, 1 открыта) и задержка закрытия на сервере. */
    final float[] anim = new float[6];
    final int[] hold = new int[6];
    private float boxYaw = Float.NaN;

    /** Материал кузова, номер предмета и привязка к пути (пригодятся для движения). */
    String mat = "steel";
    UUID train;
    UUID seg;
    double segS;
    int dir = 1;

    TrainEntity(EntityType<?> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    @Override protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(MODEL, "");
        builder.add(LIVERY, 0);
        builder.add(MAIN, -1);
        builder.add(STRIPE, -1);
        builder.add(DOORS, 0);
    }

    TrainModels.Model model() { return TrainModels.model(dataTracker.get(MODEL)); }

    int livery() { return dataTracker.get(LIVERY); }

    int customMain() { return dataTracker.get(MAIN); }

    int customStripe() { return dataTracker.get(STRIPE); }

    int main() { return customMain() >= 0 ? customMain() : model().livery(livery()).main(); }

    int stripe() { return customStripe() >= 0 ? customStripe() : model().livery(livery()).stripe(); }

    int roof() { return model().livery(livery()).roof(); }

    int under() { return model().livery(livery()).under(); }

    void setup(String model, int livery, int main, int stripe, String mat, UUID train) {
        dataTracker.set(MODEL, model);
        dataTracker.set(LIVERY, livery);
        dataTracker.set(MAIN, main);
        dataTracker.set(STRIPE, stripe);
        this.mat = mat;
        this.train = train;
    }

    boolean hasInterior() { return dataTracker != null && !TrainShapes.built(model()).solids().isEmpty(); }

    int doors() { return dataTracker.get(DOORS); }

    boolean doorOpen(int i) { return (doors() >> i & 1) != 0; }

    /** Габарит по всему корпусу (по осям мира): по нему игрок целится изнутри. */
    @Override protected Box calculateBoundingBox() {
        if (dataTracker == null) return super.calculateBoundingBox();
        double hl = model().length() / 2, yaw = Math.toRadians(getYaw());
        double ex = Math.abs(Math.sin(yaw)) * hl + Math.abs(Math.cos(yaw)) * 1.7;
        double ez = Math.abs(Math.cos(yaw)) * hl + Math.abs(Math.sin(yaw)) * 1.7;
        double dy = Math.abs(Math.sin(Math.toRadians(getPitch()))) * hl;
        return new Box(getX() - ex, getY() - dy, getZ() - ez, getX() + ex, getY() + 4.9 + dy, getZ() + ez);
    }

    @Override public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (data == MODEL) setBoundingBox(calculateBoundingBox());
    }

    /** Целиться в корпус можно только изнутри: снаружи хитбокс не мешает строить. */
    @Override public boolean canHit() { return getWorld().isClient && Rolling.local.test(this); }

    @Override public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND || !hasInterior()) return ActionResult.PASS;
        Object[] pick = Interior.pickSeat(this, player);
        if (pick == null) return ActionResult.PASS;
        if (!getWorld().isClient) Rolling.sit(this, player, (Integer) pick[0], (Interior.Seat) pick[1]);
        return ActionResult.SUCCESS;
    }

    /** Двери открываются сами, когда рядом игрок. */
    private void doorLogic() {
        World w = getWorld();
        if (w.isClient) {
            for (int i = 0; i < 6; i++) {
                float target = doorOpen(i) ? 1f : 0f;
                anim[i] += Math.max(-0.12f, Math.min(0.12f, target - anim[i]));
            }
            return;
        }
        if (age % 3 != 0 || !hasInterior()) return;
        int bits = doors();
        double yaw = Math.toRadians(getYaw()), pitch = Math.toRadians(getPitch()), h = model().length() / 2;
        for (int i = 0; i < 6; i++) {
            boolean near = false;
            for (PlayerEntity p : w.getPlayers()) {
                if (p.isSpectator() || p.squaredDistanceTo(this) > (h + 8) * (h + 8)) continue;
                double[] m = Interior.model(this, p.getX(), p.getY(), p.getZ());
                near = near || Interior.sensor(i, m, h);
            }
            if (near) hold[i] = 12;
            else if (hold[i] > 0) hold[i] -= 3;
            boolean want = hold[i] > 0;
            if (want != ((bits >> i & 1) != 0)) {
                bits = want ? bits | 1 << i : bits & ~(1 << i);
                Vec3d at = Interior.world(this, i < 4 ? (i < 2 ? -1.5 : 1.5) : 0, 2.0,
                    i < 4 ? (i % 2 == 0 ? 1 : -1) * (h - 1.1) : (i == 4 ? h : -h));
                w.playSound(null, at.x, at.y, at.z, want ? SoundEvents.BLOCK_IRON_DOOR_OPEN : SoundEvents.BLOCK_IRON_DOOR_CLOSE,
                    SoundCategory.BLOCKS, 0.5f, want ? 1.2f : 1.0f);
            }
        }
        if (bits != doors()) dataTracker.set(DOORS, bits);
    }

    @Override public boolean isCollidable() { return false; }

    @Override public boolean isAttackable() { return false; }

    @Override public boolean damage(DamageSource source, float amount) { return false; }

    @Override public boolean isFireImmune() { return true; }

    @Override public void tick() {
        if (boxYaw != getYaw()) {
            boxYaw = getYaw();
            setBoundingBox(calculateBoundingBox());
        }
        doorLogic();
    }

    @Override protected void readCustomDataFromNbt(NbtCompound nbt) {
        dataTracker.set(MODEL, nbt.getString("model"));
        dataTracker.set(LIVERY, nbt.getInt("livery"));
        dataTracker.set(MAIN, nbt.contains("main") ? nbt.getInt("main") : -1);
        dataTracker.set(STRIPE, nbt.contains("stripe") ? nbt.getInt("stripe") : -1);
        mat = nbt.contains("mat") ? nbt.getString("mat") : "steel";
        train = nbt.containsUuid("train") ? nbt.getUuid("train") : null;
        seg = nbt.containsUuid("seg") ? nbt.getUuid("seg") : null;
        segS = nbt.getDouble("s");
        dir = nbt.contains("dir") ? nbt.getInt("dir") : 1;
    }

    @Override protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putString("model", dataTracker.get(MODEL));
        nbt.putInt("livery", livery());
        nbt.putInt("main", customMain());
        nbt.putInt("stripe", customStripe());
        nbt.putString("mat", mat);
        if (train != null) nbt.putUuid("train", train);
        if (seg != null) nbt.putUuid("seg", seg);
        nbt.putDouble("s", segS);
        nbt.putInt("dir", dir);
    }
}
