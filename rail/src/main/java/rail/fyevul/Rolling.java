package rail.fyevul;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.DyeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.GameRules;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Подвижной состав на путях: постановка, выбор лучом, покраска, снятие. */
final class Rolling {
    private Rolling() {}

    static final double REACH = 6.0, HALF_W = 1.5;

    /** Клиент: наводиться на корпус можно, только находясь внутри (задаётся в RailClient). */
    static java.util.function.Predicate<TrainEntity> local = t -> false;

    /** Посадить игрока на место; на нижней полке второй клик — лечь или сесть обратно. */
    /** Клик по месту или по двери купе. */
    static void use(TrainEntity t, PlayerEntity p, int index, Interior.Seat seat) {
        if (seat.kind() == 3) {
            boolean open = t.toggleDoor((int) seat.yaw());
            Vec3d at = Interior.world(t, seat.x(), seat.y(), seat.z());
            t.getWorld().playSound(null, at.x, at.y, at.z, open ? SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN : SoundEvents.BLOCK_WOODEN_TRAPDOOR_CLOSE,
                SoundCategory.BLOCKS, 0.6f, open ? 0.9f : 0.8f);
            return;
        }
        sit(t, p, index, seat);
    }

    static void sit(TrainEntity t, PlayerEntity player, int index, Interior.Seat seat) {
        ServerWorld w = (ServerWorld) t.getWorld();
        if (player.getVehicle() instanceof SeatEntity cur) {
            if (t.getUuid().equals(cur.train) && cur.index == index && seat.kind() == 1) {
                boolean lie = !cur.lying();
                cur.setLying(lie);
                settle(cur, t, seat, lie);
                return;
            }
            player.stopRiding();
        }
        SeatEntity e = Rail.SEAT_TYPE.create(w);
        if (e == null) return;
        e.train = t.getUuid();
        e.index = index;
        boolean lie = seat.kind() == 2;
        e.setLying(lie);
        settle(e, t, seat, lie);
        w.spawnEntity(e);
        player.startRiding(e, true);
    }

    /** Положение места: сидя — чуть ниже сиденья; лёжа — тело вдоль полки, голова к подушке (seat.lie — курс модели). */
    static void settle(SeatEntity e, TrainEntity t, Interior.Seat seat, boolean lie) {
        double x = seat.x(), y = seat.y() - 0.6, z = seat.z(), yaw = seat.yaw();
        if (lie) {
            double f = Math.toRadians(seat.lie());
            // игрок в позе сна рисуется от ног: центр тела — в 0.9 блока по линии от головы к ногам
            x = seat.x() + 0.9 * Math.cos(f);
            z = seat.z() - 0.9 * Math.sin(f);
            y = seat.y() + 0.13;
            yaw = seat.lie();
        }
        Vec3d pos = Interior.world(t, x, y, z);
        // сидя курс складывается с курсом вагона; поза сна рисуется «зеркально»: направление к голове = (−cos F, sin F)
        float ey = lie ? (float) (yaw - t.getYaw()) : (float) (t.getYaw() + yaw);
        e.refreshPositionAndAngles(pos.x, pos.y, pos.z, ey, 0);
        e.exit = Interior.world(t, t.model().id().equals("rest") ? 0.0 : 0.95, 1.0, seat.z());
    }

    private static final Map<String, Integer> DYES = Map.ofEntries(
        Map.entry("white", 0xf0f0f0), Map.entry("orange", 0xf9801d), Map.entry("magenta", 0xc74ebd),
        Map.entry("light_blue", 0x3ab3da), Map.entry("yellow", 0xfed83d), Map.entry("lime", 0x80c71f),
        Map.entry("pink", 0xf38baa), Map.entry("gray", 0x474f52), Map.entry("light_gray", 0x9d9d97),
        Map.entry("cyan", 0x169c9c), Map.entry("purple", 0x8932b8), Map.entry("blue", 0x3c44aa),
        Map.entry("brown", 0x835432), Map.entry("green", 0x5e7c16), Map.entry("red", 0xb02e26),
        Map.entry("black", 0x1d1d21));

    static int dyeColor(DyeItem dye) { return DYES.getOrDefault(dye.getColor().getName(), 0xf0f0f0); }

    // ------------------------------------------------------------------ геометрия

    /** Пересечение луча (в мире) с габаритом поезда; расстояние или -1. */
    static double hit(TrainEntity t, Vec3d eye, Vec3d dir, double reach) {
        double yaw = Math.toRadians(t.getYaw()), pitch = Math.toRadians(t.getPitch());
        double[] o = toModel(eye.x - t.getX(), eye.y - t.getY(), eye.z - t.getZ(), yaw, pitch);
        double[] d = toModel(dir.x, dir.y, dir.z, yaw, pitch);
        double hl = t.model().length() / 2;
        double[] lo = {-HALF_W, 0.3, -hl}, hi = {HALF_W, 4.7, hl};
        double t0 = 0, t1 = reach;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1e-9) {
                if (o[i] < lo[i] || o[i] > hi[i]) return -1;
            } else {
                double a = (lo[i] - o[i]) / d[i], b = (hi[i] - o[i]) / d[i];
                if (a > b) { double x = a; a = b; b = x; }
                t0 = Math.max(t0, a);
                t1 = Math.min(t1, b);
                if (t0 > t1) return -1;
            }
        }
        return t0;
    }

    private static double[] toModel(double x, double y, double z, double yaw, double pitch) {
        double x1 = x * Math.cos(yaw) + z * Math.sin(yaw);
        double z1 = -x * Math.sin(yaw) + z * Math.cos(yaw);
        double y2 = y * Math.cos(pitch) + z1 * Math.sin(pitch);
        double z2 = -y * Math.sin(pitch) + z1 * Math.cos(pitch);
        return new double[] {x1, y2, z2};
    }

    /** Ближайший поезд на луче: {TrainEntity, расстояние} или null. */
    static Object[] raycast(World world, Vec3d eye, Vec3d dir, double reach) {
        Box area = new Box(eye, eye.add(dir.multiply(reach))).expand(24);
        TrainEntity best = null;
        double bd = reach;
        for (TrainEntity t : world.getEntitiesByClass(TrainEntity.class, area, e -> !e.isRemoved())) {
            double d = hit(t, eye, dir, reach);
            if (d >= 0 && d <= bd) { bd = d; best = t; }
        }
        return best == null ? null : new Object[] {best, bd};
    }

    private static double proj(double yaw, double hl, double hw, double ax, double az) {
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), sx = Math.cos(yaw), sz = Math.sin(yaw);
        return hl * Math.abs(fx * ax + fz * az) + hw * Math.abs(sx * ax + sz * az);
    }

    /** Пересекаются ли два кузова (прямоугольники на плане); буфера могут соприкасаться. */
    static boolean overlap(double x1, double z1, double yaw1, double hl1, double x2, double z2, double yaw2, double hl2) {
        double a = Math.toRadians(yaw1), b = Math.toRadians(yaw2);
        double[][] axes = {{-Math.sin(a), Math.cos(a)}, {Math.cos(a), Math.sin(a)}, {-Math.sin(b), Math.cos(b)}, {Math.cos(b), Math.sin(b)}};
        double dx = x2 - x1, dz = z2 - z1;
        for (double[] ax : axes) {
            double d = Math.abs(dx * ax[0] + dz * ax[1]);
            if (d > proj(a, hl1 - 0.3, HALF_W - 0.1, ax[0], ax[1]) + proj(b, hl2 - 0.3, HALF_W - 0.1, ax[0], ax[1])) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ постановка

    /** Ставит поезд из данных предмета на путь у точки; null — готово, иначе причина отказа. */
    static String place(ServerWorld world, PlayerEntity player, NbtCompound data, double hx, double hy, double hz) {
        TrainModels.Model m = TrainModels.model(data.getString("model"));
        List<TrackEntity> segs = Tracks.near(world, hx, hy, hz);
        Object[] found = Tracks.nearestLine(segs, hx, hy, hz, 1.8);
        if (found == null) return "Ставь на рельсы: клик по пути";
        TrackEntity seg = (TrackEntity) found[0];
        double s = (Double) found[1], half = m.pivot() / 2;
        double need = m.pivot() + 0.6;
        if (seg.len() < need) return String.format("Участок короче %.0f блоков — состав не поместится", need);
        s = Math.max(half + 0.3, Math.min(seg.len() - half - 0.3, s));
        double[] a = seg.at(s - half), b = seg.at(s + half);
        double ly = Math.toRadians(player.getYaw());
        int dir = (b[0] - a[0]) * -Math.sin(ly) + (b[2] - a[2]) * Math.cos(ly) >= 0 ? 1 : -1;
        double fx = dir * (b[0] - a[0]), fy = dir * (b[1] - a[1]), fz = dir * (b[2] - a[2]);
        float yaw = (float) Math.toDegrees(Math.atan2(-fx, fz));
        float pitch = (float) Math.toDegrees(-Math.atan2(fy, Math.hypot(fx, fz)));
        double cx = (a[0] + b[0]) / 2, cy = (a[1] + b[1]) / 2, cz = (a[2] + b[2]) / 2;
        double reach = m.length() / 2 + 6;
        for (TrainEntity o : world.getEntitiesByClass(TrainEntity.class,
            new Box(cx - reach - 20, cy - 6, cz - reach - 20, cx + reach + 20, cy + 6, cz + reach + 20), e -> !e.isRemoved())) {
            if (Math.abs(o.getY() - cy) < 3.5
                && overlap(cx, cz, yaw, m.length() / 2, o.getX(), o.getZ(), o.getYaw(), o.model().length() / 2)) {
                return "Здесь уже стоит вагон";
            }
        }
        TrainEntity e = Rail.TRAIN_TYPE.create(world);
        if (e == null) return "Не удалось поставить";
        e.refreshPositionAndAngles(cx, cy, cz, yaw, pitch);
        UUID id = data.containsUuid("train") ? data.getUuid("train") : UUID.randomUUID();
        e.setup(m.id(), data.getInt("livery"), data.contains("c1") ? data.getInt("c1") : -1,
            data.contains("c2") ? data.getInt("c2") : -1, data.contains("mat") ? data.getString("mat") : "steel", id);
        e.seg = seg.getUuid();
        e.segS = s;
        e.dir = dir;
        world.spawnEntity(e);
        return null;
    }

    static ItemStack pickup(TrainEntity t) {
        UUID id = t.train != null ? t.train : UUID.randomUUID();
        ItemStack stack = TrainParts.train(t.model(), t.mat, id, t.livery(), t.customMain(), t.customStripe());
        t.discard();
        return stack;
    }

    static String liveryName(TrainEntity t) {
        TrainModels.Model m = t.model();
        String base = m.livery(t.livery()).name();
        return t.customMain() >= 0 || t.customStripe() >= 0 ? "своя (" + base + ")" : base;
    }

    // ------------------------------------------------------------------ использование предметов на поезде

    static ActionResult use(PlayerEntity p, World w, Hand hand, double blockDist) {
        ItemStack st = p.getStackInHand(hand);
        boolean dye = st.getItem() instanceof DyeItem, kit = st.isOf(Rail.PAINT), wrench = st.isOf(Rail.WRENCH);
        if (!dye && !kit && !wrench) return ActionResult.PASS;
        Object[] hit = raycast(w, p.getEyePos(), Vec3d.fromPolar(p.getPitch(), p.getYaw()), REACH);
        if (hit == null || (Double) hit[1] > blockDist) return ActionResult.PASS;
        if (w.isClient) return ActionResult.SUCCESS;
        TrainEntity t = (TrainEntity) hit[0];
        TrainModels.Model m = t.model();
        if (dye) {
            int color = dyeColor((DyeItem) st.getItem());
            if (p.isSneaking()) {
                t.getDataTracker().set(TrainEntity.STRIPE, color);
                Rail.say(p, "Полоса перекрашена");
            } else {
                t.getDataTracker().set(TrainEntity.MAIN, color);
                Rail.say(p, "Кузов перекрашен (присядь — покрасишь полосу)");
            }
            if (!p.getAbilities().creativeMode) st.decrement(1);
        } else if (kit) {
            int n = m.liveries().size();
            if (n < 2) {
                Rail.say(p, "У этой модели одна окраска");
            } else {
                int next = Math.floorMod(t.livery() + (p.isSneaking() ? -1 : 1), n);
                t.getDataTracker().set(TrainEntity.LIVERY, next);
                t.getDataTracker().set(TrainEntity.MAIN, -1);
                t.getDataTracker().set(TrainEntity.STRIPE, -1);
                Rail.say(p, "Окраска: " + m.livery(next).name() + " (" + (next + 1) + "/" + n + ")");
            }
        } else if (p.isSneaking()) {
            ItemStack back = pickup(t);
            if (!p.getInventory().insertStack(back)) p.dropItem(back, false);
            Rail.say(p, "Снято с путей: " + m.title());
        } else {
            Rail.say(p, m.title() + " · " + m.country() + " · окраска: " + liveryName(t) + " (присядь + ключ — снять)");
        }
        return ActionResult.SUCCESS;
    }

    static void register() {
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playC2S().register(SitPayload.ID, SitPayload.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(SitPayload.ID, (payload, ctx) -> {
            ServerPlayerEntity p = ctx.player();
            if (p.isSpectator() || !(p.getServerWorld().getEntityById(payload.train()) instanceof TrainEntity t) || !t.hasInterior()) return;
            java.util.List<Interior.Seat> seats = TrainShapes.built(t.model()).seats();
            if (payload.index() < 0 || payload.index() >= seats.size()) return;
            Interior.Seat seat = seats.get(payload.index());
            Vec3d at = Interior.world(t, seat.x(), seat.y(), seat.z());
            if (at.squaredDistanceTo(p.getEyePos()) > 36) return;
            use(t, p, payload.index(), seat);
        });
        // лёжа на койке ночью все засыпают и ночь пропускается; днём можно просто лежать
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            long time = world.getTimeOfDay();
            if (time % 24000 < 12542 || world.getPlayers().isEmpty()) return;
            int total = 0, lying = 0;
            for (ServerPlayerEntity p : world.getPlayers()) {
                if (p.isSpectator()) continue;
                total++;
                if (p.getVehicle() instanceof SeatEntity s && s.lying() && s.lieTicks >= 100) lying++;
            }
            if (lying == 0 || lying * 100 < world.getGameRules().getInt(GameRules.PLAYERS_SLEEPING_PERCENTAGE) * total) return;
            world.setTimeOfDay(time - time % 24000 + 24000);
            world.setWeather(0, 0, false, false);
            for (ServerPlayerEntity p : world.getPlayers()) if (p.getVehicle() instanceof SeatEntity) p.stopRiding();
        });
        // если дверь закрылась или поезд поставили на игрока — вытолкнуть
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 4 != 0) return;
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (p.hasVehicle() || p.isSpectator()) continue;
                for (TrainEntity t : Interior.trains(p.getWorld(), p.getBoundingBox().expand(3))) {
                    Vec3d fix = Interior.unstick(t, p);
                    if (fix != null) p.teleport(p.getServerWorld(), fix.x, fix.y, fix.z, p.getYaw(), p.getPitch());
                }
            }
        });
        UseBlockCallback.EVENT.register((p, w, hand, hit) -> use(p, w, hand, p.getEyePos().distanceTo(hit.getPos())));
        UseItemCallback.EVENT.register((p, w, hand) -> {
            ItemStack stack = p.getStackInHand(hand);
            return use(p, w, hand, Double.MAX_VALUE) == ActionResult.SUCCESS ? TypedActionResult.success(stack)
                : TypedActionResult.pass(stack);
        });
    }

    // ------------------------------------------------------------------ предметы

    /** Готовый вагон или локомотив: клик по пути ставит его. */
    static final class TrainItem extends TrainParts.Part {
        TrainItem(Settings settings) { super(settings); }

        @Override public ActionResult useOnBlock(ItemUsageContext ctx) {
            World world = ctx.getWorld();
            PlayerEntity player = ctx.getPlayer();
            if (player == null) return ActionResult.PASS;
            if (world.isClient || !(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
            NbtCompound data = TrainParts.data(ctx.getStack());
            if (!data.contains("model")) {
                Rail.say(player, "§eЭто пустышка: возьми поезд из цеха сборки");
                return ActionResult.FAIL;
            }
            String error = place(sw, player, data, ctx.getHitPos().x, ctx.getHitPos().y, ctx.getHitPos().z);
            if (error != null) {
                Rail.say(player, "§c" + error);
                return ActionResult.FAIL;
            }
            if (!player.getAbilities().creativeMode) ctx.getStack().decrement(1);
            return ActionResult.SUCCESS;
        }
    }

    /** Малярный набор: клик по вагону листает заводские окраски, присесть — назад. */
    static final class PaintKit extends Item {
        PaintKit(Settings settings) { super(settings); }

        @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.literal("§7Клик по вагону или локомотиву — следующая заводская окраска"));
            tooltip.add(Text.literal("§7Присесть + клик — предыдущая"));
            tooltip.add(Text.literal("§7Красители: клик — кузов, присесть + клик — полоса"));
        }
    }
}
