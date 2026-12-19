package rail.fyevul;

import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public final class RailTest implements FabricGameTest {
    private static boolean near(double a, double b, double eps) { return Math.abs(a - b) <= eps; }

    private static void clear(ServerWorld w, BlockPos b) {
        for (TrackEntity t : Tracks.near(w, b.getX(), b.getY(), b.getZ())) t.discard();
    }

    private static void load(ServerWorld w, BlockPos b) {
        for (int dx = -3; dx <= 5; dx++) for (int dz = -4; dz <= 7; dz++) w.getChunk(b.add(dx * 16, 0, dz * 16));
    }

    private static List<TrackEntity> all(ServerWorld w, BlockPos b) { return Tracks.near(w, b.getX(), b.getY(), b.getZ()); }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rail", tickLimit = 400)
    public void geometry(TestContext ctx) {
        var p = TrackGeo.plan(0, 0, 0, 0, -10, 0, 10);
        ctx.assertTrue(p.ok(), "arc plan " + p.error());
        ctx.assertTrue(near(p.radius(), 10, 0.01) && near(p.endYaw(), Math.PI / 2, 0.001), "arc radius/turn " + p);
        ctx.assertTrue(near(p.len(), 10 * Math.PI / 2, 0.01), "arc length " + p.len());
        double[] e = TrackGeo.at(0, 0, 0, 0, p.k(), 0, p.len());
        ctx.assertTrue(near(e[0], -10, 0.01) && near(e[2], 10, 0.01), "arc end " + e[0] + "," + e[2]);
        var q = TrackGeo.plan(0, 0, 0, 0, 0, 2, 20);
        ctx.assertTrue(q.ok() && q.k() == 0 && near(q.len(), 20, 1e-6) && near(q.slope(), 0.1, 1e-6), "grade check " + q);
        ctx.assertTrue(!TrackGeo.plan(0, 0, 0, 0, 0, 0, -10).ok(), "behind rejected");
        ctx.assertTrue(!TrackGeo.plan(0, 0, 0, 0, -3, 0, 3).ok(), "tight radius rejected");
        ctx.assertTrue(!TrackGeo.plan(0, 0, 0, 0, 0, 5, 20).ok(), "steep grade rejected");
        ctx.assertTrue(!TrackGeo.plan(0, 0, 0, 0, 0, 0, 120).ok(), "too long rejected");
        var n = TrackGeo.nearest(0, 0, 0, 0, 0, 0, 20, 1.0, 7.3);
        ctx.assertTrue(near(n[0], 7.3, 0.05) && near(n[1], 1.0, 0.05), "nearest " + n[0] + " " + n[1]);
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rail", tickLimit = 600)
    public void layout(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos b = ctx.getAbsolutePos(new BlockPos(0, 2, 0));
        load(w, b);
        double x = b.getX() + 0.5, y = b.getY(), z = b.getZ() + 0.5;
        clear(w, b);

        // 1. прямой участок, затем поворот цепочкой
        Tracks.Point st = Tracks.snapStart(w, x, y, z, 0);
        ctx.assertTrue(!st.node() && near(st.yaw(), 0, 1e-6), "start on ground " + st);
        Tracks.Result r1 = Tracks.build(w, st, x, y, z + 20);
        ctx.assertTrue(r1.ok() && r1.next() != null, "straight " + r1.message());
        Tracks.Result r2 = Tracks.build(w, r1.next(), x - 10, y, z + 30);
        ctx.assertTrue(r2.ok(), "curve " + r2.message());
        ctx.assertTrue(all(w, b).size() == 2, "two segments " + all(w, b).size());
        for (TrackEntity t : all(w, b)) ctx.assertTrue(t.flags() == 0, "joint is not a switch " + t.flags());
        ctx.assertTrue(r2.next() != null && near(r2.next().yaw(), Math.PI / 2, 0.01), "curve end heading " + r2.next().yaw());
        clear(w, b);

        // 2. ответвление от середины пути: стрелка
        Tracks.Result a = Tracks.build(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + 20);
        ctx.assertTrue(a.ok(), "main " + a.message());
        Tracks.Point mid = Tracks.snapStart(w, x + 0.3, y, z + 10, 0);
        ctx.assertTrue(mid.node() && mid.splitSeg() != null && near(mid.splitAt(), 10, 0.5), "mid start " + mid);
        Tracks.Result br = Tracks.build(w, mid, x - 6, y, z + 30);
        ctx.assertTrue(br.ok(), "branch " + br.message());
        List<TrackEntity> segs = all(w, b);
        ctx.assertTrue(segs.size() == 3, "split made 3 segments: " + segs.size());
        int switches = 0, off = 0;
        for (TrackEntity t : segs) {
            if (t.flag(TrackEntity.SWITCH_START)) switches++;
            if (t.flag(TrackEntity.OFF_START)) off++;
            ctx.assertTrue(!t.flag(TrackEntity.SWITCH_END) && !t.flag(TrackEntity.OFF_END), "no end flags");
        }
        ctx.assertTrue(switches == 2 && off == 1, "switch flags " + switches + "/" + off);
        TrackEntity branch = null, main2 = null;
        for (TrackEntity t : segs) {
            if (t.flag(TrackEntity.OFF_START)) branch = t;
            else if (t.flag(TrackEntity.SWITCH_START)) main2 = t;
        }
        ctx.assertTrue(branch != null && main2 != null && near(branch.slope(), 0, 1e-6) && branch.k() > 0, "branch is the new one");
        String m1 = Tracks.toggleNear(w, x, y, z + 10);
        ctx.assertTrue(m1 != null && m1.contains("из 2"), "toggle " + m1);
        ctx.assertTrue(!branch.flag(TrackEntity.OFF_START) && main2.flag(TrackEntity.OFF_START), "flipped");
        Tracks.toggleNear(w, x, y, z + 10);
        ctx.assertTrue(branch.flag(TrackEntity.OFF_START) && !main2.flag(TrackEntity.OFF_START), "flipped back");
        ctx.assertTrue(Tracks.toggleNear(w, x + 40, y, z) == null, "no switch far away");

        // NBT и сериализация
        NbtCompound nbt = new NbtCompound();
        branch.writeNbt(nbt);
        TrackEntity copy = Rail.TRACK_TYPE.create(w);
        copy.readNbt(nbt);
        ctx.assertTrue(near(copy.len(), branch.len(), 1e-3) && near(copy.k(), branch.k(), 1e-6)
            && copy.flags() == branch.flags() && near(copy.getX(), branch.getX(), 1e-6), "nbt round trip");

        // удаление ответвления снимает стрелку
        double[] bp = branch.at(branch.len() / 2);
        ctx.assertTrue(Tracks.removeNear(w, bp[0], bp[1], bp[2]), "removed branch");
        ctx.assertTrue(all(w, b).size() == 2, "two left " + all(w, b).size());
        for (TrackEntity t : all(w, b)) ctx.assertTrue(t.flags() == 0, "switch cleared " + t.flags());
        clear(w, b);

        // 3. перекрёсток: два пути пересекаются, никаких стрелок
        Tracks.Result c1 = Tracks.build(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + 30);
        Tracks.Result c2 = Tracks.build(w, Tracks.snapStart(w, x - 15, y, z + 15, -90), x + 15, y, z + 15);
        ctx.assertTrue(c1.ok() && c2.ok(), "crossing " + c1.message() + " / " + c2.message());
        ctx.assertTrue(all(w, b).size() == 2, "crossing has 2 segments " + all(w, b).size());
        for (TrackEntity t : all(w, b)) ctx.assertTrue(t.flags() == 0, "crossing is not a switch");
        clear(w, b);

        // 4. стыки: плавный принимается, с изломом — отказ
        Tracks.Result s = Tracks.build(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + 20);
        ctx.assertTrue(s.ok(), "base " + s.message());
        Tracks.Point back = new Tracks.Point(x + 8, y, z + 38, Math.PI, false, null, 0);
        Tracks.Result bad = Tracks.build(w, back, x, y, z + 20);
        ctx.assertTrue(!bad.ok() && bad.message().contains("излом"), "kink rejected: " + bad.message());
        Tracks.Point straight = new Tracks.Point(x, y, z + 40, Math.PI, false, null, 0);
        Tracks.Result good = Tracks.build(w, straight, x, y, z + 20);
        ctx.assertTrue(good.ok() && good.next() == null, "smooth join " + good.message());
        ctx.assertTrue(all(w, b).size() == 2 && all(w, b).stream().allMatch(t -> t.flags() == 0), "joined");
        clear(w, b);
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rail", tickLimit = 600)
    public void items(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos b = ctx.getAbsolutePos(new BlockPos(0, 2, 0));
        load(w, b);
        clear(w, b);
        var player = ctx.createMockPlayer(GameMode.CREATIVE);
        player.setYaw(0);
        ItemStack layer = new ItemStack(Rail.LAYER);
        player.setStackInHand(Hand.MAIN_HAND, layer);
        BlockPos g1 = b.add(0, -1, 0), g2 = b.add(0, -1, 12), g3 = b.add(0, -1, 24);
        BlockPos[] clicks = {g1, g2};
        for (BlockPos g : clicks) {
            var res = layer.getItem().useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND,
                new BlockHitResult(Vec3d.ofCenter(g).add(0, 0.5, 0), Direction.UP, g, false)));
            ctx.assertTrue(res.isAccepted(), "click accepted " + res);
        }
        ctx.assertTrue(all(w, b).size() == 1, "item laid a track " + all(w, b).size());
        var data = layer.get(DataComponentTypes.CUSTOM_DATA);
        ctx.assertTrue(data != null && data.copyNbt().contains("x"), "chain continues");
        // клик сбоку не работает
        var side = layer.getItem().useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(g3), Direction.NORTH, g3, false)));
        ctx.assertTrue(!side.isAccepted(), "side face refused");
        player.setSneaking(true);
        layer.getItem().useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(g3).add(0, 0.5, 0), Direction.UP, g3, false)));
        ctx.assertTrue(layer.get(DataComponentTypes.CUSTOM_DATA) == null, "sneak cancels");
        // ключ: убрать участок
        ItemStack wrench = new ItemStack(Rail.WRENCH);
        player.setStackInHand(Hand.MAIN_HAND, wrench);
        var rm = wrench.getItem().useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND,
            new BlockHitResult(new Vec3d(b.getX() + 0.5, b.getY(), b.getZ() + 6.5), Direction.UP, g1.add(0, 0, 6), false)));
        ctx.assertTrue(rm.isAccepted() && all(w, b).isEmpty(), "wrench removed " + all(w, b).size());
        clear(w, b);
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rail", tickLimit = 600)
    public void solid(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos b = ctx.getAbsolutePos(new BlockPos(0, 2, 0));
        load(w, b);
        clear(w, b);
        double x = b.getX() + 0.5, y = b.getY(), z = b.getZ() + 0.5;
        // чужой твёрдый блок на пути остаётся на месте
        w.setBlockState(b.add(0, 0, 5), Blocks.STONE.getDefaultState());
        Tracks.Result r = Tracks.build(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + 20);
        ctx.assertTrue(r.ok(), "build " + r.message());
        BlockPos on = b.add(0, 0, 10);
        BlockState st = w.getBlockState(on);
        ctx.assertTrue(st.isOf(Rail.BED) && st.get(BedBlock.H) == 4, "bed under track " + st);
        ctx.assertTrue(near(st.getCollisionShape(w, on).getMax(net.minecraft.util.math.Direction.Axis.Y), 0.25, 1e-6), "bed height");
        ctx.assertTrue(w.getBlockState(on.east()).isOf(Rail.BED) && w.getBlockState(on.west()).isOf(Rail.BED), "bed is wide");
        ctx.assertTrue(!w.getBlockState(on.east(3)).isOf(Rail.BED), "bed is not too wide");
        ctx.assertTrue(w.getBlockState(b.add(0, 0, 5)).isOf(Blocks.STONE), "foreign block kept");

        // блоки на путь ставить нельзя, рядом можно, ломать основание нельзя
        var player = ctx.createMockPlayer(GameMode.CREATIVE);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.STONE));
        var onTop = UseBlockCallback.EVENT.invoker().interact(player, w, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(on).add(0, 0.2, 0), Direction.UP, on, false));
        ctx.assertTrue(onTop == ActionResult.FAIL, "no block on the track " + onTop);
        BlockPos sideTarget = on.up();
        var above = UseBlockCallback.EVENT.invoker().interact(player, w, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(sideTarget.east()), Direction.WEST, sideTarget.east(), false));
        ctx.assertTrue(above == ActionResult.FAIL, "no block above the track from the side " + above);
        BlockPos free = on.east(6);
        var beside = UseBlockCallback.EVENT.invoker().interact(player, w, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(free), Direction.UP, free, false));
        ctx.assertTrue(beside == ActionResult.PASS, "free place is fine " + beside);
        ctx.assertTrue(!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(w, player, on, st, null), "bed cannot be broken");

        // путь убран — основание убрано
        ctx.assertTrue(Tracks.removeNear(w, x, y, z + 10), "removed");
        ctx.assertTrue(w.getBlockState(on).isAir() && w.getBlockState(on.east()).isAir(), "bed removed " + w.getBlockState(on));
        ctx.assertTrue(w.getBlockState(b.add(0, 0, 5)).isOf(Blocks.STONE), "foreign block still there");
        w.setBlockState(b.add(0, 0, 5), Blocks.AIR.getDefaultState());

        // подъём: основание идёт вверх вместе с путём
        Tracks.Result up = Tracks.build(w, Tracks.snapStart(w, x, y, z, 0), x, y + 2, z + 20);
        ctx.assertTrue(up.ok(), "climb " + up.message());
        BlockState low = w.getBlockState(b.add(0, 0, 5));
        ctx.assertTrue(low.isOf(Rail.BED) && low.get(BedBlock.H) >= 11 && low.get(BedBlock.H) <= 14, "climb low " + low);
        ctx.assertTrue(w.getBlockState(b.add(0, 1, 10)).isOf(Rail.BED), "climb middle " + w.getBlockState(b.add(0, 1, 10)));
        ctx.assertTrue(w.getBlockState(b.add(0, 2, 20)).isOf(Rail.BED), "climb end " + w.getBlockState(b.add(0, 2, 20)));
        clear(w, b);
        ctx.waitAndRun(10, () -> {
            ctx.assertTrue(w.getBlockState(b.add(0, 1, 10)).isAir() && w.getBlockState(b.add(0, 2, 20)).isAir(), "climb removed");

            // перекрёсток: убрали один путь — второй остался целым
            Tracks.build(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + 30);
            Tracks.build(w, Tracks.snapStart(w, x - 15, y, z + 15, -90), x + 15, y, z + 15);
            ctx.assertTrue(w.getBlockState(b.add(10, 0, 15)).isOf(Rail.BED), "east-west bed");
            ctx.assertTrue(Tracks.removeNear(w, x + 10, y, z + 15), "removed east-west");
            ctx.assertTrue(w.getBlockState(b.add(10, 0, 15)).isAir(), "east-west bed gone");
            ctx.assertTrue(w.getBlockState(b.add(0, 0, 15)).isOf(Rail.BED) && w.getBlockState(b.add(0, 0, 25)).isOf(Rail.BED), "crossing cell kept");
            clear(w, b);
        ctx.complete();
        });
    }
}
