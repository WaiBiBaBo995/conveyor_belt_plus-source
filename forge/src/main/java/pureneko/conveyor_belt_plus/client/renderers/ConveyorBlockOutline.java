package pureneko.conveyor_belt_plus.client.renderers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import pureneko.conveyor_belt_plus.blocks.ChuteBlock;
import pureneko.conveyor_belt_plus.blocks.ConveyorSplitterBlock;

/** Vanilla lines write depth before translucent terrain. Draw these two models' edges after it. */
public record ConveyorBlockOutline(BlockPos pos, VoxelShape shape) {
    private static ConveyorBlockOutline pending;

    public static void select(RenderHighlightEvent.Block event) {
        var level = Minecraft.getInstance().level;
        var pos = event.getTarget().getBlockPos();
        if (level == null || !level.getWorldBorder().isWithinBounds(pos)) return;
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChuteBlock || state.getBlock() instanceof ConveyorSplitterBlock)) return;

        // A chute sharing its block with a support can select either shape depending on the viewer.
        var context = CollisionContext.of(event.getCamera().getEntity());
        pending = new ConveyorBlockOutline(pos.immutable(), state.getShape(level, pos, context));
        event.setCanceled(true);
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) pending = null;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || pending == null) return;
        var outline = pending;
        pending = null;
        var camera = event.getCamera().getPosition();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        var pose = event.getPoseStack().last();
        double x = outline.pos.getX() - camera.x;
        double y = outline.pos.getY() - camera.y;
        double z = outline.pos.getZ() - camera.z;
        outline.shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
            // Voxel edges are axis aligned. The line shader needs a unit tangent at both ends.
            float dx = (float) Math.signum(x1 - x0);
            float dy = (float) Math.signum(y1 - y0);
            float dz = (float) Math.signum(z1 - z0);
            lines.vertex(pose.pose(), (float) (x + x0), (float) (y + y0), (float) (z + z0))
                    .color(0, 0, 0, 102).normal(pose.normal(), dx, dy, dz).endVertex();
            lines.vertex(pose.pose(), (float) (x + x1), (float) (y + y1), (float) (z + z1))
                    .color(0, 0, 0, 102).normal(pose.normal(), dx, dy, dz).endVertex();
        });
        buffers.endBatch(RenderType.lines());
    }
}
