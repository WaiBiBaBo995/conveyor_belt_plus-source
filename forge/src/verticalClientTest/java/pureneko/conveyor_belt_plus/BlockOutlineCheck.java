package pureneko.conveyor_belt_plus;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import pureneko.conveyor_belt_plus.registry.BlockContent;

import java.io.IOException;
import java.nio.file.Files;

/** Compare the same view with selection off, on, and on with entity debug boxes (F3+B). */
final class BlockOutlineCheck {
    private static final BlockPos POS = new BlockPos(0, 124, 0);
    private static int fixture, ticks;
    private static NativeImage plain;
    private static int leaks;
    private static volatile Vec3 pinned;
    private static ArmorStand stand;

    static boolean tick(Minecraft client) throws IOException {
        var player = client.player;
        var server = client.getSingleplayerServer();
        if (server == null || player == null || client.level == null) return false;
        if (++ticks == 1) {
            client.gameRenderer.setRenderBlockOutline(false);
            client.getEntityRenderDispatcher().setRenderHitBoxes(false);
            var block = fixture == 0 ? BlockContent.CHUTE_BLOCK.get() : BlockContent.SPLITTER.get();
            var id = player.getUUID();
            server.execute(() -> {
                var world = server.overworld();
                var viewer = server.getPlayerList().getPlayer(id);
                viewer.setGameMode(GameType.CREATIVE);
                viewer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                viewer.getAbilities().flying = true;
                viewer.onUpdateAbilities();
                viewer.setNoGravity(true);
                world.setDayTime(6000);
                // A bright background exposes any line that punches through the metal frame.
                for (int x = -5; x <= 5; x++) for (int y = -4; y <= 4; y++)
                    world.setBlockAndUpdate(POS.offset(x, y, -2), Blocks.SEA_LANTERN.defaultBlockState());
                world.setBlockAndUpdate(POS, block.defaultBlockState());
                if (stand == null) {
                    // A real entity beside the fixture exercises the debug line pass.
                    stand = new ArmorStand(world, 2.25, POS.getY() - .25, .5);
                    stand.setNoGravity(true);
                    world.addFreshEntity(stand);
                }
                viewer.teleportTo(world, 1.65, POS.getY() + 1.20 - viewer.getEyeHeight(), 3.35, 155, 12);
                pinned = viewer.position();
            });
        }
        if (pinned == null) return false;
        player.setPos(pinned);
        player.setDeltaMovement(Vec3.ZERO);
        player.setNoGravity(true);
        if (ticks != 100 && ticks != 116 && ticks != 132) return false;
        if (!(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !hit.getBlockPos().equals(POS)) throw new AssertionError("Missed selection fixture " + fixture);
        var dir = client.gameDirectory.toPath().resolve("vertical-screenshots");
        Files.createDirectories(dir);
        String name = fixture == 0 ? "chute" : "splitter";
        if (plain == null) {
            plain = Screenshot.takeScreenshot(client.getMainRenderTarget());
            plain.writeToFile(dir.resolve(name + "-plain.png"));
            client.gameRenderer.setRenderBlockOutline(true);
            return false;
        }
        boolean debug = client.getEntityRenderDispatcher().shouldRenderHitBoxes();
        try (var selected = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
            selected.writeToFile(dir.resolve(name + (debug ? "-debug.png" : "-selected.png")));
            int cx = selected.getWidth() / 2, cy = selected.getHeight() / 2, radius = Math.min(cx, cy) / 2;
            int brighter = 0, darker = 0;
            for (int y = cy - radius; y < cy + radius; y++) for (int x = cx - radius; x < cx + radius; x++) {
                if (Math.abs(x - cx) < 15 && Math.abs(y - cy) < 15) continue; // crosshair
                int delta = brightness(selected.getPixelRGBA(x, y)) - brightness(plain.getPixelRGBA(x, y));
                if (delta > 60) brighter++;
                if (delta < -60) darker++;
            }
            System.out.println("Block selection " + name + " debug=" + debug + " darker=" + darker + " brighter=" + brighter);
            if (darker < 25) throw new AssertionError("Selection is missing on " + name);
            leaks += brighter;
        }
        if (!debug) {
            client.getEntityRenderDispatcher().setRenderHitBoxes(true);
            return false;
        }
        plain.close();
        plain = null;
        client.getEntityRenderDispatcher().setRenderHitBoxes(false);
        ticks = 0;
        pinned = null;
        if (++fixture < 2) return false;
        server.execute(() -> {
            stand.discard();
            stand = null;
        });
        if (leaks > 0) throw new AssertionError("Black selection lines brightened " + leaks + " pixels");
        return true;
    }

    private static int brightness(int rgb) {
        return (rgb & 255) + ((rgb >> 8) & 255) + ((rgb >> 16) & 255);
    }
}
