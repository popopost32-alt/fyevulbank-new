package rail.fyevul;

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
 * Участок пути: прямая или дуга с постоянным уклоном. Позиция сущности — начало участка.
 * Всё, что нужно клиенту для рисования, лежит в DataTracker; на сервере те же числа сохраняются в NBT.
 */
final class TrackEntity extends Entity {
    static final TrackedData<Float> YAW0 = DataTracker.registerData(TrackEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Float> CURV = DataTracker.registerData(TrackEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Float> LEN = DataTracker.registerData(TrackEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Float> SLOPE = DataTracker.registerData(TrackEntity.class, TrackedDataHandlerRegistry.FLOAT);
    static final TrackedData<Integer> FLAGS = DataTracker.registerData(TrackEntity.class, TrackedDataHandlerRegistry.INTEGER);

    /** Биты FLAGS: «выключен» — поезд сюда не поедет; «стрелка» — в этом конце есть развилка. */
    static final int OFF_START = 1, OFF_END = 2, SWITCH_START = 4, SWITCH_END = 8;

    /** Кэш геометрии для рисования (клиент). Сбрасывается при смене данных. */
    Object renderCache;

    TrackEntity(EntityType<?> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    @Override protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(YAW0, 0f);
        builder.add(CURV, 0f);
        builder.add(LEN, 1f);
        builder.add(SLOPE, 0f);
        builder.add(FLAGS, 0);
    }

    double yaw0() { return dataTracker.get(YAW0); }

    double k() { return dataTracker.get(CURV); }

    double len() { return dataTracker.get(LEN); }

    double slope() { return dataTracker.get(SLOPE); }

    int flags() { return dataTracker.get(FLAGS); }

    boolean flag(int bit) { return (flags() & bit) != 0; }

    void setBit(int bit, boolean on) {
        int f = flags();
        dataTracker.set(FLAGS, on ? f | bit : f & ~bit);
    }

    void setShape(double yaw0, double k, double len, double slope) {
        dataTracker.set(YAW0, (float) yaw0);
        dataTracker.set(CURV, (float) k);
        dataTracker.set(LEN, (float) len);
        dataTracker.set(SLOPE, (float) slope);
        refreshBox();
    }

    /** Точка на расстоянии s от начала: {x, y, z, курс}. */
    double[] at(double s) {
        return TrackGeo.at(getX(), getY(), getZ(), yaw0(), k(), slope(), s);
    }

    double endYaw() { return yaw0() + k() * len(); }

    /** Курс «наружу» из конца: начало смотрит назад, конец — вперёд. */
    double outward(boolean start) { return start ? yaw0() + Math.PI : endYaw(); }

    /** Курс «внутрь» участка из конца. */
    double inward(boolean start) { return start ? yaw0() : endYaw() + Math.PI; }

    double[] endPos(boolean start) { return at(start ? 0 : len()); }

    @Override protected Box calculateBoundingBox() {
        if (dataTracker == null) return super.calculateBoundingBox();
        double len = len();
        double minX = getX(), maxX = getX(), minZ = getZ(), maxZ = getZ();
        double minY = getY(), maxY = getY();
        for (double s = 0; s <= len + 1e-6; s += 1.0) {
            double[] p = at(Math.min(s, len));
            minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
            minZ = Math.min(minZ, p[2]); maxZ = Math.max(maxZ, p[2]);
            minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]);
        }
        double[] e = at(len);
        minX = Math.min(minX, e[0]); maxX = Math.max(maxX, e[0]);
        minZ = Math.min(minZ, e[2]); maxZ = Math.max(maxZ, e[2]);
        minY = Math.min(minY, e[1]); maxY = Math.max(maxY, e[1]);
        return new Box(minX - 1.8, minY - 0.5, minZ - 1.8, maxX + 1.8, maxY + 2.5, maxZ + 1.8);
    }

    void refreshBox() {
        renderCache = null;
        setBoundingBox(calculateBoundingBox());
    }

    @Override public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (data == YAW0 || data == CURV || data == LEN || data == SLOPE) refreshBox();
        else if (data == FLAGS) renderCache = null;
    }

    /** Убрали участок (ключом, командой kill) — вместе с ним уходит основание. Выгрузка чанка сюда не относится. */
    @Override public void onRemoved() {
        super.onRemoved();
        Entity.RemovalReason reason = getRemovalReason();
        if (reason != null && reason.shouldDestroy() && !getWorld().isClient && dataTracker != null) {
            Tracks.unsync(getWorld(), this, Tracks.cells(this));
        }
    }

    @Override public boolean canHit() { return false; }

    @Override public boolean isCollidable() { return false; }

    @Override public boolean isAttackable() { return false; }

    @Override public boolean damage(DamageSource source, float amount) { return false; }

    @Override public boolean isFireImmune() { return true; }

    @Override public void tick() {
        // участок пути ничего не делает сам
    }

    @Override protected void readCustomDataFromNbt(NbtCompound nbt) {
        dataTracker.set(YAW0, nbt.getFloat("yaw0"));
        dataTracker.set(CURV, nbt.getFloat("k"));
        dataTracker.set(LEN, Math.max(0.5f, nbt.getFloat("len")));
        dataTracker.set(SLOPE, nbt.getFloat("slope"));
        dataTracker.set(FLAGS, nbt.getInt("flags"));
        refreshBox();
    }

    @Override protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putFloat("yaw0", (float) yaw0());
        nbt.putFloat("k", (float) k());
        nbt.putFloat("len", (float) len());
        nbt.putFloat("slope", (float) slope());
        nbt.putInt("flags", flags());
    }
}
