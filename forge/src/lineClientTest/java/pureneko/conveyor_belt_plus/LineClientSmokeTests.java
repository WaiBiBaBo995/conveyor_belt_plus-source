package pureneko.conveyor_belt_plus;

import java.nio.file.Files;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.glfw.GLFW;
import pureneko.conveyor_belt_plus.blocks.*;
import pureneko.conveyor_belt_plus.client.BeltPickupTarget;
import pureneko.conveyor_belt_plus.client.renderers.BeltOutlineRenderer;
import pureneko.conveyor_belt_plus.client.screens.SplitterScreen;
import pureneko.conveyor_belt_plus.registry.*;
import pureneko.conveyor_belt_plus.util.BeltLayout;
import static net.minecraft.core.Direction.*;

/** An isolated real-client fixture. Synthetic events stay inside this test client. */
@EventBusSubscriber(modid = ConveyorBeltPlus.MOD_ID, value = Dist.CLIENT)
public final class LineClientSmokeTests {
    private static final BlockPos SPLIT = new BlockPos(8, 120, 0);
    private static final BlockPos SOURCE = SPLIT.west(32);
    private static final BlockPos STAND = SPLIT.west(4);
    private static int phase, ticks;
    private static volatile boolean ready;
    private static volatile Throwable failure;

    private static void advance() { phase++; ticks = 0; }
    private static void check(boolean success, String message) { if (!success) throw new AssertionError(message); }

    private static BlockHitResult hit(BlockPos pos, Direction face) {
        return new BlockHitResult(pos.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)), face, pos, false);
    }

    private static void setup(ServerPlayer player) {
        var world = player.serverLevel();
        world.setDayTime(6000);
        world.setWeatherParameters(3000, 0, false, false);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        for (int x = -30; x <= 22; x++) for (int z = -7; z <= 9; z++) {
            var floor = new BlockPos(x, 119, z);
            world.setBlockAndUpdate(floor, (z == -2 || z == 2 ? Blocks.POLISHED_DEEPSLATE
                    : (x & 3) == 0 ? Blocks.STONE_BRICKS : Blocks.SMOOTH_STONE).defaultBlockState());
        }
        world.setBlockAndUpdate(SOURCE.west(), Blocks.BARREL.defaultBlockState());
        world.setBlockAndUpdate(SPLIT, BlockContent.SPLITTER.get().defaultBlockState());
        var splitter = (ConveyorSplitterBlockEntity) world.getBlockEntity(SPLIT);
        var end = SPLIT.east(6);
        world.setBlockAndUpdate(end.east(), Blocks.BARREL.defaultBlockState());
        world.setBlockAndUpdate(end, BlockContent.CHUTE_BLOCK.get().defaultBlockState().setValue(ChuteBlock.FACING, WEST));
        check(splitter.connectOutgoing(EAST, end, WEST, List.of(), 2), "east belt");
        ((ChuteBlockEntity) world.getBlockEntity(end)).connectIncoming(WEST, SPLIT);
        splitter.configure(WEST, false, -1, -1, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get(), 2));
        player.getInventory().setItem(11, new ItemStack(ItemContent.CHUTE.get()));
        player.getInventory().setItem(12, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get()));
        check(player.gameMode.useItemOn(player, world, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                hit(SOURCE.west(), EAST)).consumesAction(), "use barrel with belt");
        check(ComponentContent.BELT_START.contains(player.getMainHandItem()) && player.containerMenu == player.inventoryMenu,
                "belt selection takes precedence over the barrel menu");
        player.teleportTo(world, 5.5, 120, 1.4, -106.70f, 19.7f);
    }

    private static final BlockPos PAINT_START = new BlockPos(-3, 120, 0);
    private static final List<net.minecraft.world.item.Item> DYES = List.of(Items.LIME_DYE, Items.YELLOW_DYE, Items.CYAN_DYE);
    private static int lane;

    private static void setupPaint(ServerPlayer player) {
        var world = player.serverLevel();
        world.setDayTime(6000);
        world.setWeatherParameters(3000, 0, false, false);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        for (int x = -16; x <= 16; x++) for (int z = -19; z <= 6; z++) {
            var material = Math.abs(x) == 5 || z == -6 || z == 2 ? Blocks.POLISHED_DEEPSLATE
                    : z % 2 == 0 ? Blocks.SMOOTH_STONE : Blocks.LIGHT_GRAY_CONCRETE;
            world.setBlockAndUpdate(new BlockPos(x, 119, z), material.defaultBlockState());
        }
        var chutes = List.of(BlockContent.CHUTE_BLOCK.get(), BlockContent.ADVANCED_CHUTE.get(), BlockContent.ULTIMATE_CHUTE.get());
        for (int i = 0; i < chutes.size(); i++) {
            var start = PAINT_START.north(i * 2);
            var brace = start.east(3);
            var end = start.east(6);
            var state = chutes.get(i).defaultBlockState();
            world.setBlockAndUpdate(start.west(), Blocks.BARREL.defaultBlockState());
            world.setBlockAndUpdate(end.east(), Blocks.BARREL.defaultBlockState());
            world.setBlockAndUpdate(start, state.setValue(ChuteBlock.FACING, EAST));
            world.setBlockAndUpdate(end, state.setValue(ChuteBlock.FACING, WEST));
            world.setBlockAndUpdate(brace, pureneko.conveyor_belt_plus.util.BeltLayout.support(EAST));
            var source = (ChuteBlockEntity) world.getBlockEntity(start);
            check(source.connectOutgoing(EAST, end, WEST, List.of(), i + 1), "connect dye lane " + i);
            ConveyorNodeUtil.get(world, end).connectIncoming(WEST, start);
            source.installMounts(EAST, BeltMounts.capture(world, 2, List.of(brace), List.of()).withCuts(List.of(brace)));
        }
        aimPaint(player);
    }

    private static void aimPaint(ServerPlayer player) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DYES.get(lane)));
        player.setShiftKeyDown(true);
        player.teleportTo(player.serverLevel(), 1.85, 120, 2 - 2 * lane, 180, 28.5f);
    }

    private static void paintTick(Minecraft mc) throws java.io.IOException {
        if (phase == 60) mc.options.keyShift.setDown(true);
        if (!ready || ticks < 15 || mc.screen != null) return;
        if (phase == 62) {
            if (ticks < 30) return;
            shot(mc, "14-dyed-belts");
            Files.writeString(mc.gameDirectory.toPath().resolve("line-smoke-success.txt"),
                    "Shift-use, consumption, support boundaries and all three dyed client meshes passed");
            advance();
            mc.stop();
            return;
        }
        var start = PAINT_START.north(lane * 2);
        if (!(mc.level.getBlockEntity(start) instanceof ChuteBlockEntity chute) || chute.renderedModel == null) return;
        if (phase == 60) {
            if (!mc.player.isShiftKeyDown() || !mc.player.getMainHandItem().is(DYES.get(lane))
                    || !new BeltLink.Key(start, EAST).equals(BeltPickupTarget.surface())) return;
            check(chute.getBeltPaint().isEmpty(), "initial client belt should be clear");
            var use = new InteractionKeyMappingTriggered(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
            MinecraftForge.EVENT_BUS.post(use);
            check(use.isCanceled() && use.shouldSwingHand(), "Shift-use must send the dye request");
            advance();
            return;
        }
        if (!mc.player.getMainHandItem().isEmpty() || chute.getBeltPaint().isEmpty()) return;
        int dye = BeltDye.rgb((net.minecraft.world.item.DyeItem) DYES.get(lane));
        check(chute.getBeltPaint().colorAt(.25) == BeltPaint.CLEAR && chute.getBeltPaint().colorAt(.75) == dye,
                "only the hit side of the middle support should change");
        boolean tinted = false;
        for (var face : chute.renderedModel) {
            if (face.dye() == BeltPaint.CLEAR) continue;
            check(face.dye() == dye && face.a().u() == 1f / 6 && face.b().u() == 5f / 6,
                    "the central two thirds should sample the tinted atlas");
            tinted = true;
        }
        check(tinted, "renderer rebuilt the tinted mesh");
        if (++lane < DYES.size()) {
            phase = 60;
            ticks = 0;
            server(mc, LineClientSmokeTests::aimPaint);
        } else {
            mc.options.keyShift.setDown(false);
            mc.options.hideGui = true;
            server(mc, p -> {
                p.setShiftKeyDown(false);
                p.serverLevel().setBlockAndUpdate(new BlockPos(0, 122, 3), Blocks.SMOOTH_STONE.defaultBlockState());
                p.teleportTo(p.serverLevel(), .5, 123, 3.5, 180, 42);
            });
            advance();
        }
    }

    // Run with -PlineClientSmoke=true -PlineSeamSmoke=true to isolate an off-centre repair.
    private static final BlockPos SEAM_START = STAND.west(16);
    private static final BlockPos SEAM_EXIT = STAND.east(16).south();
    private static final BlockPos SHORT_SEAM = STAND.north(6);

    private static void setupSeam(ServerPlayer player) {
        var world = player.serverLevel();
        world.setDayTime(6000);
        world.setWeatherParameters(3000, 0, false, false);
        player.setGameMode(GameType.SPECTATOR);
        for (int x = -14; x <= 40; x++) for (int z = -18; z <= 7; z++)
            world.setBlockAndUpdate(new BlockPos(x, 119, z), Blocks.GRASS_BLOCK.defaultBlockState());

        var start = SEAM_START;
        var originalEnd = start.east(48).south();
        for (var pos : List.of(start, STAND, SEAM_EXIT, originalEnd))
            world.setBlockAndUpdate(pos, BeltLayout.support(EAST));
        var source = ConveyorNodeUtil.support(world, start);
        var stand = ConveyorNodeUtil.support(world, STAND);
        var exit = ConveyorNodeUtil.support(world, SEAM_EXIT);
        var path = ChuteBlockEntity.BeltData.createAt(start, EAST, originalEnd, WEST, List.of(), false,
                0, 0, start.getCenter(), originalEnd.getCenter());
        double cut = path.arcPath().nearestProgress(STAND.getCenter());
        double nextCut = path.arcPath().nearestProgress(SEAM_EXIT.getCenter());
        check(path.arcPath().position(cut).distanceTo(STAND.getCenter()) > .15
                && path.arcPath().position(nextCut).distanceTo(SEAM_EXIT.getCenter()) > .15, "off-centre cuts");
        var shape = BeltShape.of(path);
        check(source.connectPlanned(EAST, STAND, WEST, List.of(), 1,
                new BeltMounts(1, List.of(), List.of(), List.of(), shape.slice(0, cut), BeltPaint.EMPTY)), "left span");
        stand.connectIncoming(WEST, start);
        check(exit.connectPlanned(EAST, originalEnd, WEST, List.of(), 1,
                new BeltMounts(1, List.of(), List.of(), List.of(), shape.slice(nextCut, 1), BeltPaint.EMPTY)), "right span");
        ConveyorNodeUtil.support(world, originalEnd).connectIncoming(WEST, SEAM_EXIT);
        var plan = BeltLayout.plan(world, STAND, EAST, SEAM_EXIT, WEST, List.of(), null, null, null, true, true);
        check(plan != null && plan.blocked() == null, "plan repair between retained spans");
        plan.toPlace().forEach((pos, facing) -> world.setBlockAndUpdate(pos, BeltLayout.support(facing)));
        var repair = BeltMounts.capture(world, plan.units(), List.copyOf(plan.braces().keySet()), List.of())
                .withCuts(plan.cuts()).withShape(plan.path());
        check(stand.connectPlanned(EAST, SEAM_EXIT, WEST, List.of(), 1, repair), "connect repair");
        exit.connectIncoming(WEST, STAND);
        player.teleportTo(world, 5.2, 120.53, 2.12, 157, 48);
    }

    private static ConveyorSplitterBlockEntity.Route renderedRoute(Minecraft mc, BlockPos pos) {
        var stand = ConveyorNodeUtil.support(mc.level, pos);
        if (stand == null) return null;
        var routes = stand.getRoutes().iterator();
        if (!routes.hasNext()) return null;
        var route = routes.next();
        return route.renderedModel == null ? null : route;
    }

    private static void checkSeam(Minecraft mc) throws java.io.IOException {
        var before = renderedRoute(mc, SEAM_START);
        var repair = renderedRoute(mc, STAND);
        var after = renderedRoute(mc, SEAM_EXIT);
        if (before == null || repair == null || after == null) return;
        shot(mc, "15-support-seam");
        checkEdges(SEAM_START, before, STAND, repair);
        checkEdges(STAND, repair, SEAM_EXIT, after);
        server(mc, LineClientSmokeTests::setupShortSeam);
        advance();
    }

    private static void setupShortSeam(ServerPlayer player) {
        var world = player.serverLevel();
        var originalStart = SHORT_SEAM.west(8).north(2);
        var end = SHORT_SEAM.east();
        world.setBlockAndUpdate(SHORT_SEAM, BeltLayout.support(EAST));
        world.setBlockAndUpdate(end, BeltLayout.support(EAST));
        var path = ChuteBlockEntity.BeltData.createAt(originalStart, EAST, end, WEST, List.of(), false,
                0, 0, originalStart.getCenter(), end.getCenter());
        double cut = path.arcPath().nearestProgress(SHORT_SEAM.getCenter());
        var tail = BeltShape.of(path).slice(cut, 1);
        check(ConveyorNodeUtil.support(world, SHORT_SEAM).connectPlanned(EAST, end, WEST, List.of(), 1,
                new BeltMounts(1, List.of(), List.of(), List.of(), tail, BeltPaint.EMPTY)), "short retained span");
        ConveyorNodeUtil.support(world, end).connectIncoming(WEST, SHORT_SEAM);
        player.teleportTo(world, 5.54, 120.15, -4.42, 154, 47);
    }

    private static void checkShortSeam(Minecraft mc) throws java.io.IOException {
        var route = renderedRoute(mc, SHORT_SEAM);
        if (route == null) return;
        shot(mc, "16-short-seam");
        var mesh = route.renderedModel;
        check(route.getBeltData().totalLength() < 1 && mesh.length > 0, "short belt rendered");
        for (int i = 0; i < mesh.length; i += 4) {
            var top = mesh[i];
            // This lane travels east. Both edges must advance and the width must stay north/south.
            check(top.a().z() - top.b().z() > .65 && top.d().z() - top.c().z() > .65
                    && top.a().x() > top.d().x() && top.b().x() > top.c().x()
                    && top.a().y() - mesh[i + 1].d().y() > .14, "short belt twisted or collapsed at " + i);
        }
        var tiny = ConveyorNodeUtil.support(mc.level, SHORT_SEAM).link(EAST).mounts().shape().slice(.25, .25001);
        var sliver = pureneko.conveyor_belt_plus.client.renderers.ChuteBeltRenderer.createSplineModel(tiny.path(), SHORT_SEAM);
        check(sliver[0].a().z() - sliver[0].b().z() > .65 && sliver[0].a().y() - sliver[1].d().y() > .14,
                "tiny retained mesh keeps its width and thickness");
        server(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get()));
            p.serverLevel().setBlockAndUpdate(SHORT_SEAM.west(4), BeltLayout.support(EAST));
            p.teleportTo(p.serverLevel(), 4.5, 120, -2.5, 180, 24.5f);
        });
        advance();
    }

    private static void clickStand(Minecraft mc, BlockPos stand) {
        check(mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(stand)
                && !mc.player.isShiftKeyDown() && BeltOutlineRenderer.previewValid(), "stand preview " + stand);
        var use = new InteractionKeyMappingTriggered(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
        MinecraftForge.EVENT_BUS.post(use);
        check(!use.isCanceled(), "aiming at a stand must not insert the belt as cargo");
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
    }

    private static void checkEdges(BlockPos start, ConveyorSplitterBlockEntity.Route before,
                                   BlockPos joint, ConveyorSplitterBlockEntity.Route after) {
        // Each unpainted section emits top, bottom, and two skirts. Compare both edges in world space.
        var last = before.renderedModel[before.renderedModel.length - 4];
        var first = after.renderedModel[0];
        var incoming = List.of(last.a(), last.b());
        var outgoing = List.of(first.d(), first.c());
        for (int i = 0; i < 2; i++) {
            var a = incoming.get(i);
            var b = outgoing.get(i);
            var left = Vec3.atLowerCornerOf(start).add(a.x(), a.y(), a.z());
            var right = Vec3.atLowerCornerOf(joint).add(b.x(), b.y(), b.z());
            check(left.distanceTo(right) < 1e-5, "support seam edge " + i + ": " + left + " vs " + right);
        }
    }

    private static void loadCargo(ServerPlayer player) {
        var world = player.serverLevel();
        var source = (ChuteBlockEntity) world.getBlockEntity(SOURCE);
        check(source != null && source.link(EAST).mounts().units() == 2 && player.getMainHandItem().isEmpty()
                && world.getBlockEntity(SOURCE.east(16)) instanceof ConveyorSupportBlockEntity, "32-block layout");
        source.pickupAccess(EAST).items().add(new ChuteBlockEntity.BeltItem(.85f, 301, new ItemStack(Items.IRON_INGOT, 48)));
        source.setChanged();
        world.getChunkSource().blockChanged(SOURCE);
        player.getInventory().setItem(15, new ItemStack(Items.IRON_INGOT, 12));
        player.getInventory().setItem(16, new ItemStack(Items.COPPER_INGOT, 6));
        player.getInventory().setItem(17, new ItemStack(Items.GOLD_INGOT, 18));
        player.teleportTo(world, -7.5, 120, 3.5, 180, 23);
    }

    private static void server(Minecraft client, java.util.function.Consumer<ServerPlayer> action) {
        var game = client.getSingleplayerServer();
        var uuid = client.player.getUUID();
        ready = false;
        game.execute(() -> {
            try { action.accept(game.getPlayerList().getPlayer(uuid)); }
            catch (Throwable error) { failure = error; }
            ready = true;
        });
    }

    private static void waitingEnd(ServerPlayer player) {
        var world = player.serverLevel();
        var a = STAND.west(4);
        world.setBlockAndUpdate(a, BlockContent.CHUTE_BLOCK.get().defaultBlockState().setValue(ChuteBlock.FACING, EAST));
        world.setBlockAndUpdate(STAND, pureneko.conveyor_belt_plus.util.BeltLayout.support(EAST));
        var source = (ChuteBlockEntity) world.getBlockEntity(a);
        check(source.connectOutgoing(EAST, STAND, WEST, List.of(), 1), "seed open end");
        ((ConveyorSupportBlockEntity) world.getBlockEntity(STAND)).connectIncoming(WEST, a);
        source.pickupAccess(EAST).items().add(new ChuteBlockEntity.BeltItem(1f, 310, new ItemStack(Items.DIAMOND, 7)));
        source.setChanged();
        world.getChunkSource().blockChanged(a);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get()));
        player.teleportTo(world, 4.5, 120, 3.5, 180, 24.5f);
    }

    private static void shot(Minecraft client, String name) throws java.io.IOException {
        var folder = client.gameDirectory.toPath().resolve("screenshots/" + client.options.languageCode);
        Files.createDirectories(folder);
        try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
            image.writeToFile(folder.resolve(name + ".png"));
            if (name.equals("14-dyed-belts")) checkDyePixels(image);
        }
    }

    // Check the framebuffer too. A missing atlas can otherwise pass all mesh checks.
    private static void checkDyePixels(com.mojang.blaze3d.platform.NativeImage image) {
        int lime = 0, yellow = 0, cyan = 0;
        for (int x = image.getWidth() / 2; x < image.getWidth() * 3 / 4; x++) {
            for (int y = image.getHeight() / 5; y < image.getHeight() * 4 / 5; y++) {
                int abgr = image.getPixelRGBA(x, y);
                int r = abgr & 255, g = abgr >> 8 & 255, b = abgr >> 16 & 255;
                if (g < 45) continue;
                if (g > r * 1.25 && g > b * 2) lime++;
                if (r >= g && r < g * 1.3 && g > b * 2) yellow++;
                if (g > r * 2 && Math.abs(g - b) < g * .25) cyan++;
            }
        }
        check(lime > 50 && yellow > 50 && cyan > 50,
                "dyed tread pixels: lime=" + lime + ", yellow=" + yellow + ", cyan=" + cyan);
    }

    private static void click(SplitterScreen screen, int x, int y) {
        x += screen.getGuiLeft();
        y += screen.getGuiTop();
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }

    private static void attack(Minecraft client) {
        client.options.keyAttack.setDown(true);
        var event = new InteractionKeyMappingTriggered(0, client.options.keyAttack, InteractionHand.MAIN_HAND); MinecraftForge.EVENT_BUS.post(event);
        check(event.isCanceled() && !event.shouldSwingHand(), "Mining a belt consumes the vanilla click");

    }

    private static int example;
    private static final String[] SCENES = {"08-turn", "09-incline", "10-lift", "11-combined"};
    private static void showExample(ServerPlayer player) {
        var world = player.serverLevel();
        var start = new BlockPos(-25 + example * 13, 120, 6);
        var brace = start.east(5);
        var out = example == 2 ? UP : EAST;
        var end = example == 2 ? start.above(7) : example == 3 ? brace : start.east(10);
        if (example == 0) brace = brace.south(2);
        if (example == 1) { end = end.above(4); brace = brace.above(2); }
        if (example == 2) brace = start.above(2);
        world.setBlockAndUpdate(start, BlockContent.CHUTE_BLOCK.get().defaultBlockState().setValue(ChuteBlock.FACING, out));
        world.setBlockAndUpdate(brace, pureneko.conveyor_belt_plus.util.BeltLayout.support(EAST));
        var source = (ChuteBlockEntity) world.getBlockEntity(start);
        if (example != 3) world.setBlockAndUpdate(end, BlockContent.CHUTE_BLOCK.get().defaultBlockState().setValue(ChuteBlock.FACING, out.getOpposite()));
        var controls = example == 0 ? List.of(brace) : List.<BlockPos>of();
        check(source.connectOutgoing(out, end, out.getOpposite(), controls, 1), "scene " + example);
        ConveyorNodeUtil.get(world, end).connectIncoming(out.getOpposite(), start);
        if (example != 3) source.installMounts(out, BeltMounts.capture(world, 2, List.of(brace), controls).withCuts(List.of(brace)));
        if (example == 3) {
            world.setBlockAndUpdate(end.east(), Blocks.BARREL.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.CHUTE.get()));
            check(player.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit(end, WEST))).consumesAction(), "mount");
            check(world.getBlockEntity(brace) instanceof ChuteBlockEntity && ConveyorNodeUtil.support(world, brace) != null, "combined");
        }
        var target = source.getBeltData().arcPath().position(switch (example) {
            case 0 -> .42;
            case 1 -> .43;
            case 2 -> .42;
            default -> .92;
        });
        var point = pureneko.conveyor_belt_plus.util.BeltGeometry.surfacePoint(source.getBeltData(), target);
        int floor = (int) Math.floor(point.y) - 1;
        if (example == 3) floor = 119;
        double distance = example == 3 ? 2.65 : 2.15;
        double offset = example == 3 ? -1.5 : 0;
        var pos = BlockPos.containing(point.x + offset, floor, point.z + distance);
        for (int dx = -2; dx <= 2; dx++) for (int dz = 0; dz <= 2; dz++)
            world.setBlockAndUpdate(pos.east(dx).south(dz), Blocks.SMOOTH_STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var yaw = (float) Math.toDegrees(Math.atan2(offset, -distance));
        var pitch = (float) Math.toDegrees(Math.atan2(floor + 1 + player.getEyeHeight() - point.y + .04, Math.hypot(offset, distance)));
        player.teleportTo(world, point.x + offset, floor + 1, point.z + distance, yaw, pitch);
    }

    private static void verifyLegacy(ServerPlayer player) {
        var world = player.serverLevel();
        var source = (ChuteBlockEntity) world.getBlockEntity(STAND.west(4));
        var splitter = (ConveyorSplitterBlockEntity) world.getBlockEntity(SPLIT);
        check(source != null && source.link(EAST).target().equals(SPLIT) && source.link(EAST).mounts().units() == 1
                && source.getBeltTier() == 2, "original 3.8.0 Forge route and cost");
        var cargo = source.pickupAccess(EAST).items();
        check(cargo.size() == 1 && cargo.getFirst().stack.is(Items.DIAMOND)
                && cargo.getFirst().stack.getCount() == 128, "old cargo");
        check(splitter.getCachedItemCount() == 21 && splitter.getCachedItemSnapshot().is(Items.COAL)
                && splitter.valve(WEST).enabled() && splitter.valve(WEST).outputRate() == -1, "old buffer and new defaults");
        check(source.isWhitelistMode() && source.getRule(0).isTagRule(), "old filter");
        for (var be : List.of(source, splitter))
            be.load(be.saveWithFullMetadata());
    }

    private static void scroll(Minecraft mc, int delta, Direction expected) {
        var event = new net.minecraftforge.client.event.InputEvent.MouseScrollingEvent(
                delta, false, false, false, 0, 0);
        MinecraftForge.EVENT_BUS.post(event);
        check(event.isCanceled() == (expected != null) && ComponentContent.BELT_APPROACH.get(mc.player.getMainHandItem()) == expected,
                "wheel " + expected);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        if (mc.player != null) {
            mc.getToasts().clear();
            mc.gui.getChat().clearMessages(true);
            if (mc.screen == null) mc.mouseHandler.releaseMouse();
        }
        try {
            if (failure != null) throw failure;
            if (++ticks > 750) throw new AssertionError("timeout");
            if (phase == 0 && ticks == 20) {
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1080, 720);
                mc.setScreen(new TitleScreen());
            }
            if (phase == 0 && ticks > 30 && mc.screen instanceof TitleScreen) {
                mc.createWorldOpenFlows().loadLevel(new TitleScreen(), "LineSmoke");
                advance();
            } else if (phase == 1 && mc.player != null && mc.level != null && mc.screen == null) {
                if (Boolean.getBoolean("conveyor.seamFixture")) {
                    mc.options.hideGui = true;
                    server(mc, LineClientSmokeTests::setupSeam);
                    phase = 70;
                    ticks = 0;
                    return;
                }
                if (Boolean.getBoolean("conveyor.paintFixture")) {
                    server(mc, LineClientSmokeTests::setupPaint);
                    phase = 60;
                    ticks = 0;
                    return;
                }
                if (Boolean.getBoolean("conveyor.legacyFixture")) {
                    server(mc, p -> p.teleportTo(p.serverLevel(), 4.5, 120, 3.5, 180, 22));
                    phase = 30;
                    ticks = 0;
                    return;
                }
                server(mc, LineClientSmokeTests::setup);
                advance();
            } else if (phase == 70 && ready && ticks > 70 && mc.screen == null) {
                checkSeam(mc);
            } else if (phase == 71 && ready && ticks > 30 && mc.screen == null) {
                checkShortSeam(mc);
            } else if (phase == 72 && ready && ticks > 32 && mc.screen == null) {
                clickStand(mc, SHORT_SEAM);
                advance();
            } else if (phase == 73 && ticks > 12 && ComponentContent.BELT_REVERSE.contains(mc.player.getMainHandItem())) {
                server(mc, p -> p.teleportTo(p.serverLevel(), .5, 120, -2.5, 180, 24.5f));
                advance();
            } else if (phase == 74 && ready && ticks > 25) {
                check(BeltOutlineRenderer.previewValid(), "upstream placement preview");
                scroll(mc, 1, SOUTH);
                scroll(mc, -1, EAST);
                advance();
            } else if (phase == 75 && ticks > 15) {
                shot(mc, "17-upstream-preview");
                clickStand(mc, SHORT_SEAM.west(4));
                advance();
            } else if (phase == 76 && ticks > 20 && mc.player.getMainHandItem().isEmpty()) {
                var source = SHORT_SEAM.west(4);
                var upstream = renderedRoute(mc, source);
                var original = renderedRoute(mc, SHORT_SEAM);
                if (upstream == null || original == null) return;
                checkEdges(source, upstream, SHORT_SEAM, original);
                check(source.equals(ConveyorNodeUtil.support(mc.level, SHORT_SEAM).inputs().get(WEST)),
                        "ordinary right-click completed an upstream extension");
                server(mc, p -> p.teleportTo(p.serverLevel(), 3, 120, -1.5, 180, 17));
                advance();
            } else if (phase == 77 && ready && ticks > 25) {
                shot(mc, "18-upstream-connected");
                // The other end has only an incoming belt. Select an empty stand first,
                // then aim back at the tail, as when replacing the final span.
                mc.options.hideGui = false;
                server(mc, p -> {
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get()));
                    p.serverLevel().setBlockAndUpdate(SHORT_SEAM.east(5), BeltLayout.support(EAST));
                    p.teleportTo(p.serverLevel(), 9.5, 120, -2.5, 180, 24.5f);
                });
                advance();
            } else if (phase == 78 && ready && ticks > 25 && !mc.player.getMainHandItem().isEmpty()) {
                clickStand(mc, SHORT_SEAM.east(5));
                advance();
            } else if (phase == 79 && ticks > 12 && SHORT_SEAM.east(5).equals(
                    ComponentContent.BELT_START.get(mc.player.getMainHandItem()))) {
                server(mc, p -> p.teleportTo(p.serverLevel(), 5.5, 120, -2.5, 180, 24.5f));
                advance();
            } else if (phase == 80 && ready && ticks > 32) {
                shot(mc, "19-tail-preview");
                clickStand(mc, SHORT_SEAM.east());
                advance();
            } else if (phase == 81 && ticks > 20 && mc.player.getMainHandItem().isEmpty()) {
                var tail = SHORT_SEAM.east();
                var previous = renderedRoute(mc, SHORT_SEAM);
                var added = renderedRoute(mc, tail);
                if (previous == null || added == null) return;
                checkEdges(SHORT_SEAM, previous, tail, added);
                check(tail.equals(ConveyorNodeUtil.support(mc.level, SHORT_SEAM.east(5)).inputs().get(WEST)),
                        "loose-first placement continues from the old tail");
                server(mc, p -> p.teleportTo(p.serverLevel(), 5, 120, -1.5, 180, 17));
                advance();
            } else if (phase == 82 && ready && ticks > 25) {
                shot(mc, "20-tail-connected");
                Files.writeString(mc.gameDirectory.toPath().resolve("line-smoke-success.txt"),
                        "Off-centre repair, short belt mesh, upstream extension and loose-first tail repair passed");
                advance();
                mc.stop();
            } else if (phase >= 60 && phase <= 62) {
                paintTick(mc);
            } else if (phase == 2 && ready && ticks > 70 && mc.screen == null
                    && mc.level.getBlockEntity(SPLIT) instanceof ConveyorSplitterBlockEntity
                    && mc.level.hasChunkAt(SOURCE) && ComponentContent.BELT_START.contains(mc.player.getMainHandItem())) {
                check(mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(SPLIT)
                        && hit.getDirection() == WEST && BeltOutlineRenderer.previewValid(), "valid preview on west face, hit "
                        + ((BlockHitResult) mc.hitResult).getDirection() + " at " + mc.hitResult.getLocation());
                shot(mc, "00-preview");
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
                server(mc, player -> {
                    player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                    player.displayClientMessage(ItemContent.BELT.get().getDescription(), true);
                });
                phase = 23;
                ticks = 0;
            } else if (phase == 23 && ready && ticks > 15) {
                shot(mc, "00-preview-armour");
                if (Boolean.getBoolean("conveyor.mountFixture")) {
                    server(mc, p -> {
                        var level = p.serverLevel();
                        var horse = new net.minecraft.world.entity.animal.horse.Horse(net.minecraft.world.entity.EntityType.HORSE, level);
                        horse.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
                        horse.setNoAi(true);
                        horse.setTamed(true);
                        horse.equipSaddle(null);
                        level.addFreshEntity(horse);
                        check(p.startRiding(horse, true), "mount the saddled horse");
                    });
                    phase = 50;
                    ticks = 0;
                    return;
                }
                mc.options.guiScale().set(2);
                mc.resizeDisplay();
                mc.player.input.shiftKeyDown = true;
                scroll(mc, 1, null);
                mc.player.input.shiftKeyDown = false;
                scroll(mc, 1, NORTH);
                phase = 24;
                ticks = 0;
            } else if (phase == 24 && ticks > 50) {
                shot(mc, "00-rotation");
                scroll(mc, -1, WEST);
                advance();
            } else if (phase == 25 && ticks > 12) {
                check(BeltOutlineRenderer.previewValid(), "wheel back to original direction");
                phase = 2;
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
                advance();
            } else if (phase == 3 && ticks > 12 && mc.level.getBlockEntity(SOURCE) instanceof ChuteBlockEntity source
                    && source.getBeltData() != null && mc.player.getMainHandItem().isEmpty()) {
                server(mc, LineClientSmokeTests::loadCargo);
                advance();
            } else if (phase == 4 && ready && ticks > 45) {
                shot(mc, "01-support");
                server(mc, player -> player.teleportTo(player.serverLevel(), 8.5, 120, 3.5, 180, 19));
                advance();
            } else if (phase == 5 && ready && ticks > 34) {
                shot(mc, "01-line");
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit(SPLIT, SOUTH));
                advance();
            } else if (phase == 6 && ticks > 10 && mc.screen instanceof SplitterScreen screen) {
                check(screen.getMenu().initialFace == SOUTH, "clicked face selected");
                click(screen, 147, 29); // east
                click(screen, 127, 50); // allowlist
                click(screen, 144, 71);
                screen.charTyped('1', 0);
                screen.charTyped('6', 0);
                screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                if (net.minecraftforge.fml.ModList.get().isLoaded("jei"))
                    JeiDropFixture.drop(screen, 0, new ItemStack(Items.IRON_INGOT));
                else screen.acceptGhost(0, new ItemStack(Items.IRON_INGOT));
                screen.acceptGhost(1, new ItemStack(Items.COPPER_INGOT));
                click(screen, 124, 92);
                click(screen, 95, 114);
                for (char c : "minecraft:logs".toCharArray()) screen.charTyped(c, 0);
                screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                advance();
            } else if (phase == 7 && ticks > 20 && mc.screen instanceof SplitterScreen screen) {
                var valve = screen.getMenu().splitter.valve(EAST);
                check(valve.outputRate() == 16 && valve.whitelist() && valve.rule(0).matches(new ItemStack(Items.IRON_INGOT))
                        && valve.rule(2).isTagRule(), "server acknowledged menu edits");
                shot(mc, "02-valves");
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
                phase = 26;
                ticks = 0;
            } else if (phase == 26 && ticks > 12 && mc.screen instanceof SplitterScreen screen) {
                shot(mc, "02-valves-scale3");
                mc.options.guiScale().set(2);
                mc.resizeDisplay();
                screen.onClose();
                phase = 7;
                server(mc, player -> {
                    check(player.getInventory().countItem(Items.IRON_INGOT) == 12, "ghost marker costs nothing");
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    player.teleportTo(player.serverLevel(), 4.5, 120, 2.2, 180, 34.4f);
                });
                advance();
            } else if (phase == 8 && ready && ticks > 20 && mc.screen == null) {
                check(BeltPickupTarget.surface() != null, "aim at belt");
                attack(mc);
                advance();
            } else if (phase == 9 && ticks == 20) {
                check(pureneko.conveyor_belt_plus.client.BeltMiningClient.renderedStage() >= 1, "visible cracks");
                shot(mc, "03-cracks");
                mc.options.keyAttack.setDown(false);
                advance();
            } else if (phase == 10 && ticks > 8) {
                check(((ChuteBlockEntity) mc.level.getBlockEntity(SOURCE)).link(EAST).target().equals(SPLIT), "release cancels");
                check(pureneko.conveyor_belt_plus.client.BeltMiningClient.renderedStage() == -1, "released");
                shot(mc, "04-cancel");
                attack(mc);
                advance();
            } else if (phase == 11 && ticks > 5) {
                check(((ChuteBlockEntity) mc.level.getBlockEntity(SOURCE)).link(EAST).target().equals(SPLIT), "reset progress");
                advance();
            } else if (phase == 12 && mc.level.getBlockEntity(SOURCE) instanceof ChuteBlockEntity source
                    && source.link(EAST) != null && source.link(EAST).target().equals(SOURCE.east(16))) {
                mc.options.keyAttack.setDown(false);
                advance();
            } else if (phase == 13 && ticks > 8) {
                shot(mc, "05-after");
                phase = 14;
                server(mc, player -> {
                    var world = player.serverLevel();
                    var splitter = (ConveyorSplitterBlockEntity) world.getBlockEntity(SPLIT);
                    var source = (ChuteBlockEntity) world.getBlockEntity(SOURCE);
                    check(splitter != null && splitter.isPortUsed(EAST) && !splitter.isPortUsed(WEST)
                            && source.link(EAST).target().equals(SOURCE.east(16))
                            && world.getBlockEntity(SOURCE.east(16)) instanceof ConveyorSupportBlockEntity, "branch preserved");
                    var drops = world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(STAND).inflate(3));
                    check(player.getInventory().countItem(ItemContent.BELT.get()) + drops.stream().filter(e -> e.getItem().is(ItemContent.BELT.get())).mapToInt(e -> e.getItem().getCount()).sum() == 1
                            && player.getInventory().countItem(Items.IRON_INGOT) - 12 + drops.stream().filter(e -> e.getItem().is(Items.IRON_INGOT)).mapToInt(e -> e.getItem().getCount()).sum() == 48,
                            "materials and cargo at hit position or collected by player: " + drops + " inv=" + player.getInventory().items);
                });
                advance();
            } else if (phase == 15 && ready) {
                server(mc, LineClientSmokeTests::waitingEnd);
                advance();
            } else if (phase == 16 && ready && ticks > 32) {
                check(mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(STAND), "aiming at the stand");
                var use = new InteractionKeyMappingTriggered(1, mc.options.keyUse, InteractionHand.MAIN_HAND); MinecraftForge.EVENT_BUS.post(use);
                check(!use.isCanceled(), "stand takes priority over inserting a belt into cargo");
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
                advance();
            } else if (phase == 17 && ticks > 12 && STAND.equals(ComponentContent.BELT_START.get(mc.player.getMainHandItem()))) {
                server(mc, player -> player.teleportTo(player.serverLevel(), 5.5, 120, 1.4, -106.70f, 19.7f));
                advance();
            } else if (phase == 18 && ready && ticks > 24) {
                check(BeltOutlineRenderer.previewValid(), "continuation preview");
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
                advance();
            } else if (phase == 19 && ticks > 25 && mc.player.getMainHandItem().isEmpty()) {
                server(mc, player -> {
                    var world = player.serverLevel();
                    var stand = (ConveyorSupportBlockEntity) world.getBlockEntity(STAND);
                    var source = (ChuteBlockEntity) world.getBlockEntity(STAND.west(4));
                    var cargo = stand.pickupAccess(EAST).items();
                    check(stand.link(EAST).target().equals(SPLIT) && source.pickupAccess(EAST).items().isEmpty()
                            && cargo.size() == 1 && cargo.getFirst().stack.is(Items.DIAMOND)
                            && cargo.getFirst().stack.getCount() == 7, "all waiting cargo continued");
                    player.teleportTo(world, 4.5, 120, 3.5, 180, 22);
                });
                advance();
            } else if (phase == 20 && ready && ticks > 18) {
                shot(mc, "06-continuation");
                server(mc, LineClientSmokeTests::showExample);
                phase = 40;
                ticks = 0;
            } else if (phase == 40 && ready && ticks > 23) {
                shot(mc, SCENES[example]);
                if (example == 3) { advance(); return; }
                check(BeltPickupTarget.surface() != null, "aim at " + SCENES[example]);
                attack(mc);
                advance();
            } else if (phase == 41 && ticks == 20) {
                if (example < 3) {
                    check(pureneko.conveyor_belt_plus.client.BeltMiningClient.renderedStage() >= 1, "cracks on " + SCENES[example]);
                    shot(mc, SCENES[example] + "-cracks");
                    mc.options.keyAttack.setDown(false);
                    example++;
                    server(mc, LineClientSmokeTests::showExample);
                    phase = 40;
                    ticks = 0;
                    return;
                }
                Files.writeString(mc.gameDirectory.toPath().resolve("line-smoke-success.txt"),
                        "32-block preview and client placement, menu input + server sync, wheel, hold attack, cancel, partial cut, branch, recovery, open-end continuation, curve/incline/lift mining and co-location passed");
                phase = 21;
                mc.stop();
            } else if (phase == 50 && ready && mc.player.jumpableVehicle() != null) {
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                        SPLIT.getCenter().add(-.5, 0, 0));
                if (ticks > 25 && BeltOutlineRenderer.previewValid()) {
                    mc.options.keyJump.setDown(true);
                    advance();
                }
            } else if (phase == 51 && ticks > 6) {
                check(mc.player.getJumpRidingScale() > 0 && BeltOutlineRenderer.previewValid(), "preview while charging jump");
                shot(mc, "00-preview-mounted");
                mc.options.keyJump.setDown(false);
                mc.setScreen(new pureneko.conveyor_belt_plus.client.screens.ConveyorConfigScreen(null));
                advance();
            } else if (phase == 52 && ticks > 12) {
                check(mc.screen instanceof pureneko.conveyor_belt_plus.client.screens.ConveyorConfigScreen,
                        "native Forge configuration screen");
                shot(mc, "13-config");
                mc.setScreen(null);
                Files.writeString(mc.gameDirectory.toPath().resolve("line-smoke-success.txt"),
                        "Saddled horse, jump charge, armour, construction preview and native Forge config screen passed");
                advance();
                mc.stop();
            } else if (phase == 30 && ready && ticks > 60) {
                server(mc, LineClientSmokeTests::verifyLegacy);
                advance();
            } else if (phase == 31 && ready && ticks > 24) {
                server(mc, LineClientSmokeTests::verifyLegacy);
                advance();
            } else if (phase == 32 && ready && ticks > 10) {
                shot(mc, "07-legacy");
                Files.writeString(mc.gameDirectory.toPath().resolve("line-smoke-success.txt"),
                        "Forge 3.8.0 save copy: route, 128 diamonds, 21 coal, tag, filter and reload passed");
                phase = 33;
                mc.stop();
            }
        } catch (Throwable error) {
            try { shot(mc, "failed-" + phase); } catch (Exception ignored) {}
            throw new AssertionError("Line client smoke phase " + phase + ", screen=" + mc.screen + ", hit=" + mc.hitResult, error);
        }
    }
}
