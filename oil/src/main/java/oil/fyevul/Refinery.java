package oil.fyevul;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Нефтеперерабатывающий завод 250×250, высотой до 50: площадка, три пустых цеха,
 * контора, две дымящие трубы и градирня. Строится постепенно, по частям каждый тик.
 */
final class Refinery {
    private Refinery() {}

    static final int HALF = 125, DEPTH = 250, HEIGHT = 50;

    /** Заполнение параллелепипеда: u — вбок (−125..124), h — вверх, v — от игрока (0..249). */
    record Fill(int u0, int h0, int v0, int u1, int h1, int v1, BlockState state) {}

    private static final class Plan {
        final List<Fill> fills = new ArrayList<>();

        void box(int u0, int h0, int v0, int u1, int h1, int v1, Block block) {
            if (u1 < u0 || h1 < h0 || v1 < v0) return; // пустой слой
            fills.add(new Fill(u0, h0, v0, u1, h1, v1, block.getDefaultState()));
        }

        /** Кольцо толщиной в блок или сплошной круг. */
        void ring(int cu, int cv, int r, int h, Block block, boolean filled) {
            for (int dv = -r; dv <= r; dv++) {
                int out = (int) Math.sqrt((r + 0.5) * (r + 0.5) - dv * dv);
                double inner = (r - 0.7) * (r - 0.7) - dv * dv;
                int in = filled || inner < 0 ? -1 : (int) Math.sqrt(inner);
                if (in < 0) {
                    box(cu - out, h, cv + dv, cu + out, h, cv + dv, block);
                } else {
                    box(cu - out, h, cv + dv, cu - Math.min(out, in + 1), h, cv + dv, block);
                    box(cu + Math.min(out, in + 1), h, cv + dv, cu + out, h, cv + dv, block);
                }
            }
        }

        private void walls(int u0, int v0, int u1, int v1, int h0, int h1, Block block) {
            box(u0, h0, v0, u1, h1, v0, block);
            box(u0, h0, v1, u1, h1, v1, block);
            box(u0, h0, v0, u0, h1, v1, block);
            box(u1, h0, v0, u1, h1, v1, block);
        }

        /** Пустой цех с окнами, пилястрами, воротами и пилообразной крышей. */
        void hall(int u0, int v0, int u1, int v1, int height) {
            box(u0, 0, v0, u1, 0, v1, Blocks.SMOOTH_STONE);
            for (int u = u0 + 6; u < u1; u += 10) {
                for (int v = v0 + 6; v < v1; v += 10) box(u, 0, v, u, 0, v, Blocks.SEA_LANTERN);
            }
            walls(u0, v0, u1, v1, 1, height, Blocks.BRICKS);
            walls(u0, v0, u1, v1, 5, 9, Blocks.LIGHT_BLUE_STAINED_GLASS);
            if (height >= 20) walls(u0, v0, u1, v1, 13, 17, Blocks.LIGHT_BLUE_STAINED_GLASS);
            for (int u = u0; u <= u1; u += 8) {
                box(u, 1, v0, u, height, v0, Blocks.LIGHT_GRAY_CONCRETE);
                box(u, 1, v1, u, height, v1, Blocks.LIGHT_GRAY_CONCRETE);
            }
            for (int v = v0; v <= v1; v += 8) {
                box(u0, 1, v, u0, height, v, Blocks.LIGHT_GRAY_CONCRETE);
                box(u1, 1, v, u1, height, v, Blocks.LIGHT_GRAY_CONCRETE);
            }
            for (int v = v0; v <= v1; v++) {
                int tooth = (v - v0) % 16, top = height + 1 + tooth / 3;
                box(u0, top, v, u1, top, v, Blocks.GRAY_CONCRETE);
                if (top > height + 1) {
                    box(u0, height + 1, v, u0, top - 1, v, Blocks.BRICKS);
                    box(u1, height + 1, v, u1, top - 1, v, Blocks.BRICKS);
                }
                if (tooth == 15 || v == v1) box(u0 + 1, height + 1, v, u1 - 1, top - 1, v, Blocks.GLASS);
            }
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            box(mu - 4, 1, v0, mu + 4, 8, v0, Blocks.AIR);
            box(mu - 4, 1, v1, mu + 4, 8, v1, Blocks.AIR);
            box(u0, 1, mv - 4, u0, 8, mv + 4, Blocks.AIR);
            box(u1, 1, mv - 4, u1, 8, mv + 4, Blocks.AIR);
        }
    }

    static List<Fill> plan() {
        Plan p = new Plan();
        p.box(-125, 0, 0, 124, 0, 249, Blocks.GRAY_CONCRETE);
        p.box(-7, 0, 0, 7, 0, 249, Blocks.BLACK_CONCRETE);
        p.box(-125, 0, 118, 124, 0, 130, Blocks.BLACK_CONCRETE);
        for (int v = 2; v < 246; v += 8) p.box(0, 0, v, 0, 0, v + 3, Blocks.YELLOW_CONCRETE);
        // забор и ворота
        p.walls(-125, 0, 124, 249, 1, 2, Blocks.LIGHT_GRAY_CONCRETE);
        for (int u = -125; u <= 124; u += 6) {
            p.box(u, 3, 0, u, 3, 0, Blocks.STONE_BRICKS);
            p.box(u, 3, 249, u, 3, 249, Blocks.STONE_BRICKS);
        }
        p.box(-8, 1, 0, 8, 3, 0, Blocks.AIR);
        p.box(-11, 1, 0, -9, 10, 2, Blocks.STONE_BRICKS);
        p.box(9, 1, 0, 11, 10, 2, Blocks.STONE_BRICKS);
        p.box(-11, 11, 1, 11, 13, 1, Blocks.RED_CONCRETE);

        p.hall(-115, 20, -20, 108, 22);
        p.hall(20, 20, 115, 108, 22);
        p.hall(-115, 140, 35, 236, 28);
        // контора
        p.walls(55, 140, 115, 164, 1, 16, Blocks.WHITE_CONCRETE);
        for (int h = 2; h <= 14; h += 4) p.walls(55, 140, 115, 164, h, h + 1, Blocks.BLUE_STAINED_GLASS);
        for (int u = 55; u <= 115; u += 6) p.box(u, 1, 140, u, 16, 140, Blocks.WHITE_CONCRETE);
        p.box(55, 17, 140, 115, 17, 164, Blocks.GRAY_CONCRETE);
        p.box(82, 1, 140, 88, 4, 140, Blocks.AIR);
        // дымовые трубы: красно-белые, наверху дымогенераторы
        for (int cu : new int[] {60, 85}) {
            for (int h = 1; h <= 48; h++) {
                p.ring(cu, 190, h < 16 ? 4 : 3, h, (h / 6) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE, false);
            }
            p.ring(cu, 190, 3, 48, Blocks.STONE_BRICKS, true);
            for (int[] at : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                p.box(cu + at[0], 49, 190 + at[1], cu + at[0], 49, 190 + at[1], Oil.CHIMNEY);
            }
        }
        // градирня
        for (int h = 1; h <= 36; h++) {
            p.ring(90, 224, towerRadius(h), h, h > 33 ? Blocks.STONE_BRICKS : Blocks.LIGHT_GRAY_CONCRETE, false);
        }
        for (int du : new int[] {-towerRadius(36), 0, towerRadius(36)}) {
            p.box(90 + du, 37, 224, 90 + du, 37, 224, Oil.CHIMNEY);
        }
        return p.fills;
    }

    static int towerRadius(int h) { return (int) Math.round(18 - 6 * Math.sin(Math.PI * Math.min(h, 36) / 48.0)); }

    private static final List<Job> JOBS = new ArrayList<>();
    private static final Map<UUID, BlockPos> CONFIRM = new HashMap<>();

    static void clear() {
        JOBS.clear();
        CONFIRM.clear();
    }

    static boolean building() { return !JOBS.isEmpty(); }

    static void start(ServerWorld world, BlockPos origin, Direction facing, PlayerEntity owner) {
        JOBS.add(new Job(world, origin, facing, owner == null ? null : owner.getUuid()));
    }

    static void tick(ServerWorld world) {
        JOBS.removeIf(job -> job.world == world && job.step());
    }

    /** Сначала проверка на сундуки и механизмы, потом расчистка, потом стройка. */
    private static final class Job {
        final ServerWorld world;
        final BlockPos origin;
        final Direction forward, side;
        final UUID owner;
        final List<Fill> fills = plan();
        final List<long[]> chunks = new ArrayList<>();
        int chunk, column, height = -3, fill;
        long index;
        final BlockPos.Mutable at = new BlockPos.Mutable();

        Job(ServerWorld world, BlockPos origin, Direction facing, UUID owner) {
            this.world = world;
            this.origin = origin;
            this.forward = facing;
            this.side = facing.rotateYCounterclockwise();
            this.owner = owner;
            BlockPos a = pos(-HALF, 0, 0), b = pos(HALF - 1, 0, DEPTH - 1);
            for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++) {
                for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++) {
                    chunks.add(new long[] {x, z});
                }
            }
        }

        private BlockPos pos(int u, int h, int v) {
            return at.set(origin.getX() + side.getOffsetX() * u + forward.getOffsetX() * v, origin.getY() + h,
                origin.getZ() + side.getOffsetZ() * u + forward.getOffsetZ() * v);
        }

        private boolean inside(BlockPos p) {
            int dx = p.getX() - origin.getX(), dz = p.getZ() - origin.getZ(), h = p.getY() - origin.getY();
            int u = dx * side.getOffsetX() + dz * side.getOffsetZ();
            int v = dx * forward.getOffsetX() + dz * forward.getOffsetZ();
            return u >= -HALF && u < HALF && v >= 0 && v < DEPTH && h >= 0 && h <= HEIGHT;
        }

        private void say(String text) {
            PlayerEntity player = owner == null ? null : world.getPlayerByUuid(owner);
            if (player != null) player.sendMessage(Text.literal(text), true);
        }

        private boolean set(BlockPos p, BlockState state) {
            BlockState old = world.getBlockState(p);
            if (old == state || old.isOf(Blocks.BEDROCK)) return false;
            world.setBlockState(p.toImmutable(), state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            return true;
        }

        /** Одна порция работы. true — закончено. */
        boolean step() {
            if (chunk < chunks.size()) {
                for (int i = 0; i < 4 && chunk < chunks.size(); i++, chunk++) {
                    var loaded = world.getChunk((int) chunks.get(chunk)[0], (int) chunks.get(chunk)[1]);
                    for (BlockPos p : loaded.getBlockEntityPositions()) {
                        if (inside(p)) {
                            say("§cНа участке есть сундук или механизм (" + p.getX() + " " + p.getY() + " "
                                + p.getZ() + "). Стройка отменена");
                            return true;
                        }
                    }
                }
                say("Проверка участка: " + 100 * chunk / chunks.size() + "%");
                return false;
            }
            int checks = 0, sets = 0;
            while (column < HALF * 2 * DEPTH && checks < 60000 && sets < 3000) {
                BlockPos p = pos(column % (HALF * 2) - HALF, height, column / (HALF * 2));
                BlockState old = world.getBlockState(p);
                checks++;
                if (height < 0) { // под площадкой засыпаем ямы и воду
                    if ((old.isAir() || !old.getFluidState().isEmpty()) && set(p, Blocks.STONE.getDefaultState())) sets++;
                } else if (!old.isAir() && set(p, Blocks.AIR.getDefaultState())) {
                    sets++;
                }
                if (++height > HEIGHT) {
                    height = -3;
                    column++;
                }
            }
            if (column < HALF * 2 * DEPTH) {
                say("Расчистка: " + 100 * column / (HALF * 2 * DEPTH) + "%");
                return false;
            }
            while (fill < fills.size() && sets < 3000 && checks < 60000) {
                Fill f = fills.get(fill);
                long w = f.u1 - f.u0 + 1, tall = f.h1 - f.h0 + 1, total = w * tall * (f.v1 - f.v0 + 1);
                BlockPos p = pos(f.u0 + (int) (index % w), f.h0 + (int) (index / w % tall),
                    f.v0 + (int) (index / w / tall));
                checks++;
                if (set(p, f.state)) sets++;
                if (++index >= total) {
                    index = 0;
                    fill++;
                }
            }
            if (fill < fills.size()) {
                say("Стройка: " + 100 * fill / fills.size() + "%");
                return false;
            }
            say("§aЗавод построен");
            return true;
        }
    }

    static final class RefineryItem extends Item {
        RefineryItem(Settings settings) { super(settings); }

        @Override public ActionResult useOnBlock(ItemUsageContext context) {
            PlayerEntity player = context.getPlayer();
            if (player == null || !(context.getWorld() instanceof ServerWorld world)) return ActionResult.SUCCESS;
            BlockPos pos = context.getBlockPos();
            if (!player.isCreative()) {
                player.sendMessage(Text.literal("Завод ставится только в творческом режиме"), false);
            } else if (pos.getY() < world.getBottomY() + 3 || pos.getY() + HEIGHT >= world.getTopY()) {
                player.sendMessage(Text.literal("Слишком высоко или низко для завода"), false);
            } else if (building()) {
                player.sendMessage(Text.literal("Один завод уже строится, подожди"), false);
            } else if (!pos.equals(CONFIRM.get(player.getUuid()))) {
                CONFIRM.put(player.getUuid(), pos.toImmutable());
                player.sendMessage(Text.literal("§eЗавод снесёт всё на участке 250×250 вперёд от этой точки "
                    + "(по 125 в стороны) и на 50 вверх. Сделай копию мира. Нажми по этому же блоку ещё раз."), false);
            } else {
                CONFIRM.remove(player.getUuid());
                start(world, pos, context.getHorizontalPlayerFacing(), player);
            }
            return ActionResult.SUCCESS;
        }
    }
}
