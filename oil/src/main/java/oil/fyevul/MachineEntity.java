package oil.fyevul;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;

/** Станок переработки: принимает нефть из трубы, после мини-игры отдаёт свой продукт. */
final class MachineEntity extends BlockEntity implements Pipes.Port {
    static final int CAPACITY = 4000, BATCH = 1000;
    final Fluid product;
    final Cooking cooking;
    int oil, output;

    MachineEntity(BlockPos pos, BlockState state) {
        super(Oil.MACHINE_ENTITY, pos, state);
        product = ((Big.Core) state.getBlock()).product();
        cooking = new Cooking(((Big.Core) state.getBlock()).kind - Big.MACHINE);
    }

    boolean rubber() { return ((Big.Core) getCachedState().getBlock()).rubber(); }

    @Override public int priority() { return 0; }

    @Override public int accept(Fluid fluid, int amount) {
        if (fluid != Fluid.OIL) return 0;
        int taken = Math.min(amount, CAPACITY - oil);
        oil += taken;
        if (taken > 0) markDirty();
        return taken;
    }

    boolean start() {
        if (cooking.state == Cooking.COOKING || oil < BATCH || output > CAPACITY - 800) return false;
        oil -= BATCH;
        cooking.start();
        markDirty();
        return true;
    }

    void tick() {
        if (cooking.state == Cooking.COOKING) {
            cooking.tick();
            if (world.getTime() % 8 == 0 && world instanceof ServerWorld server) { // пар во время варки
                server.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, pos.getY() + 1.5,
                    pos.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0.01);
            }
            if (cooking.state == Cooking.DONE) {
                output += rubber() ? cooking.result / 100 : cooking.result; // резина считается в штуках
                world.playSound(null, pos, SoundEvents.BLOCK_BREWING_STAND_BREW, SoundCategory.BLOCKS, 1, 1);
                markDirty();
            } else if (cooking.state != Cooking.COOKING) {
                world.playSound(null, pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 1, 0.6f);
            }
        }
        if (!rubber() && world.getTime() % 20 == 0 && output > 0) {
            int moved = Pipes.push(world, pos, product, Math.min(200, output), 1);
            output -= moved;
            if (moved > 0) markDirty();
        }
    }

    @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        // незаконченная варка при выходе пропадает, сырьё возвращается
        nbt.putInt("oil", oil + (cooking.state == Cooking.COOKING ? BATCH : 0));
        nbt.putInt("output", output);
    }

    @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        oil = nbt.getInt("oil");
        output = nbt.getInt("output");
    }
}
