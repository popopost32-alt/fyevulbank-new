package rail.fyevul;

import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Box;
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

    @Override public Box getVisibilityBoundingBox() {
        if (dataTracker == null) return super.getVisibilityBoundingBox();
        double r = model().length() / 2 + 2;
        return getBoundingBox().expand(r, 1.5, r);
    }

    @Override public boolean canHit() { return false; }

    @Override public boolean isCollidable() { return false; }

    @Override public boolean isAttackable() { return false; }

    @Override public boolean damage(DamageSource source, float amount) { return false; }

    @Override public boolean isFireImmune() { return true; }

    @Override public void tick() {
        // стоит на месте; движение появится на следующем этапе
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
