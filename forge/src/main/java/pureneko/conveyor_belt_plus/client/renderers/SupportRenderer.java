package pureneko.conveyor_belt_plus.client.renderers;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import pureneko.conveyor_belt_plus.blocks.ConveyorSupportBlockEntity;
import pureneko.conveyor_belt_plus.blocks.SupportPose;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;

/** Bakes only when a brace acquires a different curve. The mesh never holds the world or its owner. */
final class SupportRenderer {
    private static final RenderType STEEL = RenderType.entityCutout(ConveyorBeltPlus.id("textures/block/support_steel.png"));
    private static final WeakHashMap<ConveyorSupportBlockEntity, Mesh> CACHE = new WeakHashMap<>();
    private record Mesh(SupportPose pose, List<Vertex> vertices) {}
    private record Vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {}

    static void draw(ConveyorSupportBlockEntity stand, PoseStack matrices, MultiBufferSource consumers, int light, int overlay) {
        var pose = stand.pose();
        var mesh = CACHE.get(stand);
        if (mesh == null || mesh.pose != pose) {
            var vertices = new ArrayList<Vertex>(pose.parts().size() * 24);
            for (var part : pose.parts()) {
                int tile = part.finish().ordinal();
                for (int sign : new int[]{1, -1}) {
                    face(vertices, tile, part.centre(), part.x().scale(sign), part.y().scale(sign), part.z());
                    face(vertices, tile, part.centre(), part.y().scale(sign), part.z().scale(sign), part.x());
                    face(vertices, tile, part.centre(), part.z().scale(sign), part.x().scale(sign), part.y());
                }
            }
            mesh = new Mesh(pose, vertices);
            CACHE.put(stand, mesh);
        }
        var entry = matrices.last();
        var out = consumers.getBuffer(STEEL);
        for (var v : mesh.vertices)
            out.vertex(entry.pose(), v.x, v.y, v.z).color(255, 255, 255, 255).uv(v.u, v.v)
                    .overlayCoords(overlay).uv2(light).normal(entry.normal(), v.nx, v.ny, v.nz).endVertex();
    }

    private static void face(List<Vertex> vertices, int tile, Vec3 centre, Vec3 offset, Vec3 u, Vec3 v) {
        var mid = centre.add(offset);
        var normal = offset.normalize();
        float x = (tile % 4) * 8, y = (tile / 4) * 8;
        add(vertices, mid.subtract(u).subtract(v), x + .05f, y + 7.95f, normal);
        add(vertices, mid.add(u).subtract(v), x + 7.95f, y + 7.95f, normal);
        add(vertices, mid.add(u).add(v), x + 7.95f, y + .05f, normal);
        add(vertices, mid.subtract(u).add(v), x + .05f, y + .05f, normal);
    }

    private static void add(List<Vertex> vertices, Vec3 p, float u, float v, Vec3 normal) {
        vertices.add(new Vertex((float) p.x / 16, (float) p.y / 16, (float) p.z / 16, u / 32, v / 16,
                (float) normal.x, (float) normal.y, (float) normal.z));
    }
}
