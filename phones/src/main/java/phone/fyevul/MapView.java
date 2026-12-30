package phone.fyevul;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

/** Карта местности вокруг телефона. Строится на клиенте из загруженных чанков. */
final class MapView {
    static final int WIDTH = 108, HEIGHT = 132;
    static final Identifier ID = Phones.id("dynamic/map");
    static int scale = 1; // блоков в одном пикселе
    static int painted;   // сколько пикселей карты заполнено
    private static NativeImageBackedTexture texture;

    private static final Map<Block, Integer> TINTS = new HashMap<>();

    /**
     * У блоков наших модов нет цвета карты (асфальт, бочки, вышки, станки), поэтому
     * на карте они пропадали. Цвет берётся по названию блока; 0 — цвет не нужен.
     */
    private static int tint(BlockState state) {
        if (state.isAir()) return 0;
        return TINTS.computeIfAbsent(state.getBlock(), block -> {
            Identifier id = Registries.BLOCK.getId(block);
            if (!id.getNamespace().startsWith("fyevul")) return 0;
            String name = id.getPath();
            if (name.contains("asphalt")) return rgb(56, 56, 62);
            if (name.contains("barrel_diesel")) return rgb(214, 176, 40);
            if (name.contains("barrel") || name.contains("canister")) return rgb(196, 60, 44);
            if (name.contains("well") || name.contains("pump")) return rgb(70, 110, 160);
            if (name.contains("tower") || name.contains("antenna") || name.contains("panel")
                || name.contains("beam") || name.contains("chevron")) return rgb(205, 205, 215);
            if (name.contains("conveyor") || name.contains("hopper")) return rgb(84, 84, 96);
            if (name.contains("track") || name.contains("rail") || name.contains("station")) return rgb(134, 108, 84);
            if (name.contains("ore")) return rgb(150, 138, 124);
            if (name.contains("furnace") || name.contains("mill") || name.contains("quarry")
                || name.contains("unit") || name.contains("refinery") || name.contains("shop")
                || name.contains("machine") || name.contains("column") || name.contains("tank")
                || name.contains("chimney") || name.contains("pipe")) return rgb(118, 122, 130);
            return rgb(132, 132, 140);
        });
    }

    private static int rgb(int r, int g, int b) { return r << 16 | g << 8 | b; }

    /** Цвет в порядке ABGR с тем же затемнением, что у карты. */
    private static int shade(int rgb, MapColor.Brightness light) {
        int k = light == MapColor.Brightness.HIGH ? 255 : light == MapColor.Brightness.LOW ? 180 : 220;
        int r = (rgb >> 16 & 255) * k / 255, g = (rgb >> 8 & 255) * k / 255, b = (rgb & 255) * k / 255;
        return 0xff000000 | b << 16 | g << 8 | r;
    }

    static boolean ready() { return texture != null; }

    static void update(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null || client.player == null) return;
        if (texture == null) {
            texture = new NativeImageBackedTexture(WIDTH, HEIGHT, true);
            client.getTextureManager().registerTexture(ID, texture);
        }
        boolean ceiling = world.getDimension().hasCeiling(); // в Незере смотрим от уровня игрока
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int filled = 0;
        for (int px = 0; px < WIDTH; px++) {
            int previous = Integer.MIN_VALUE;
            for (int py = 0; py < HEIGHT; py++) {
                int bx = client.player.getBlockX() + (px - WIDTH / 2) * scale;
                int bz = client.player.getBlockZ() + (py - HEIGHT / 2) * scale;
                int color = 0xff201a16; // не загружено (порядок ABGR)
                if (world.getChunkManager().isChunkLoaded(bx >> 4, bz >> 4)) {
                    int y = ceiling ? client.player.getBlockY() + 1
                        : world.getTopY(Heightmap.Type.WORLD_SURFACE, bx, bz) - 1;
                    BlockState state = world.getBlockState(pos.set(bx, y, bz));
                    while (y > world.getBottomY() && state.getMapColor(world, pos) == MapColor.CLEAR
                        && tint(state) == 0) {
                        state = world.getBlockState(pos.set(bx, --y, bz));
                    }
                    MapColor.Brightness light = previous == Integer.MIN_VALUE || y == previous
                        ? MapColor.Brightness.NORMAL
                        : y > previous ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                    MapColor base = state.getMapColor(world, pos);
                    int tint = base == MapColor.CLEAR ? tint(state) : 0;
                    color = tint != 0 ? shade(tint, light) : base.getRenderColor(light);
                    previous = y;
                    filled++;
                }
                texture.getImage().setColor(px, py, color);
            }
        }
        painted = filled;
        texture.upload();
    }
}
