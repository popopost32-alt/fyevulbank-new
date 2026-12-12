package phone.fyevul;

import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

/** Карта местности вокруг телефона. Строится на клиенте из загруженных чанков. */
final class MapView {
    static final int WIDTH = 108, HEIGHT = 132;
    static final Identifier ID = Phones.id("dynamic/map");
    static int scale = 1; // блоков в одном пикселе
    static int painted;   // сколько пикселей карты заполнено
    private static NativeImageBackedTexture texture;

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
                    while (y > world.getBottomY() && state.getMapColor(world, pos) == MapColor.CLEAR) {
                        state = world.getBlockState(pos.set(bx, --y, bz));
                    }
                    MapColor.Brightness light = previous == Integer.MIN_VALUE || y == previous
                        ? MapColor.Brightness.NORMAL
                        : y > previous ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                    color = state.getMapColor(world, pos).getRenderColor(light);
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
