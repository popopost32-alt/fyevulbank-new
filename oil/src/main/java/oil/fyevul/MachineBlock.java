package oil.fyevul;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Станок переработки: принимает нефть из трубы, после мини-игры отдаёт свой продукт. */
final class MachineBlock extends Block implements BlockEntityProvider {
    final Fluid product;

    MachineBlock(Settings settings, Fluid product) {
        super(settings);
        this.product = product;
    }

    @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                           BlockHitResult hit) {
        if (!world.isClient && world.getBlockEntity(pos) instanceof MachineEntity machine) {
            player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (syncId, inventory, user) -> new MachineMenu(syncId, machine),
                Text.literal("Станок: " + product.title)));
        }
        return ActionResult.success(world.isClient);
    }

    @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MachineEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                                                                           BlockEntityType<T> type) {
        return world.isClient ? null : (w, pos, current, entity) -> ((MachineEntity) entity).tick();
    }

    static final class MachineEntity extends BlockEntity implements Pipes.Port {
        static final int CAPACITY = 4000, BATCH = 1000;
        final Fluid product;
        final Cooking cooking;
        int oil, output;

        MachineEntity(BlockPos pos, BlockState state) {
            super(Oil.MACHINE_ENTITY, pos, state);
            product = ((MachineBlock) state.getBlock()).product;
            cooking = new Cooking(product.ordinal() - Fluid.ASPHALT.ordinal());
        }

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
                if (cooking.state == Cooking.DONE) {
                    output += cooking.result;
                    world.playSound(null, pos, SoundEvents.BLOCK_BREWING_STAND_BREW, SoundCategory.BLOCKS, 1, 1);
                    markDirty();
                } else if (cooking.state != Cooking.COOKING) {
                    world.playSound(null, pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 1, 0.6f);
                }
            }
            if (world.getTime() % 20 == 0 && output > 0) {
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
}
