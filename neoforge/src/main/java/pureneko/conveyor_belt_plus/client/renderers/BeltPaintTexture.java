package pureneko.conveyor_belt_plus.client.renderers;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

/** A single draw can sample both the original rails and a dye-neutral animated tread. */
final class BeltPaintTexture extends SimpleTexture {
    private BeltPaintTexture(ResourceLocation original) {
        super(original);
    }

    static ResourceLocation atlas(ResourceLocation original, ResourceLocation atlas) {
        var manager = Minecraft.getInstance().getTextureManager();
        if (manager.getTexture(atlas, null) == null)
            manager.register(atlas, new BeltPaintTexture(original));
        return atlas;
    }

    // SimpleTexture reloads from the active resource pack and owns the upload and disposal.
    @Override
    protected TextureImage getTextureImage(ResourceManager resources) {
        try (var source = super.getTextureImage(resources)) {
            return new TextureImage(source.getTextureMetadata(), makeAtlas(source.getImage()));
        } catch (IOException ex) {
            return new TextureImage(ex);
        }
    }

    private static NativeImage makeAtlas(NativeImage source) {
        int w = source.getWidth(), h = source.getHeight();
        // The central rubber and its two inner strips have different brightness ranges.
        // Normalize them separately across all frames to preserve the animated relief.
        int[] low = {255, 255}, high = {0, 0};
        for (int y = 0; y < h; y++) {
            for (int x = w * 3 / 16; x < w * 13 / 16; x++) {
                int pixel = source.getPixelRGBA(x, y);
                if ((pixel >>> 24) == 0) continue;
                int value = luminance(pixel);
                int region = region(x, w);
                low[region] = Math.min(low[region], value);
                high[region] = Math.max(high[region], value);
            }
        }
        var image = new NativeImage(2 * w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int pixel = source.getPixelRGBA(x, y);
                image.setPixelRGBA(x, y, pixel);
                int region = region(x, w);
                int range = high[region] - low[region];
                double t = range <= 0 ? 1 : (luminance(pixel) - low[region]) / (double) range;
                int base = region == 0 ? 120 : 160;
                int shade = base + (int) Math.round((255 - base) * Math.sqrt(Math.max(0, Math.min(t, 1))));
                image.setPixelRGBA(x + w, y, (pixel & 0xff000000) | shade * 0x010101);
            }
        }
        return image;
    }

    private static int region(int x, int width) {
        return x >= width * 5 / 16 && x < width * 11 / 16 ? 0 : 1;
    }

    // NativeImage stores ABGR in both supported Minecraft versions.
    private static int luminance(int abgr) {
        return (54 * (abgr & 255) + 183 * ((abgr >>> 8) & 255) + 19 * ((abgr >>> 16) & 255)) >> 8;
    }
}
