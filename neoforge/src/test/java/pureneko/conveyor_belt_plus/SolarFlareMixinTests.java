package pureneko.conveyor_belt_plus;

import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.lang.invoke.MethodType;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity.BeltData;
import pureneko.conveyor_belt_plus.blocks.ConveyorNode;
import pureneko.conveyor_belt_plus.client.renderers.BeltOutlineRenderer;
import pureneko.conveyor_belt_plus.items.BeltItem;
import pureneko.conveyor_belt_plus.util.BeltLayout;

/** SolarFlare 1.0.0 requires these bytecode targets even before a player uses a belt. */
final class SolarFlareMixinTests {
    static void run() {
        var build = method(BeltItem.class, "createBelt", boolean.class, BlockPos.class, Direction.class, List.class,
                BlockPos.class, Direction.class, Level.class, ItemStack.class, Player.class, BlockPos.class, boolean.class);
        if ((build.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != Opcodes.ACC_PRIVATE)
            throw new AssertionError("BeltEndpointMixin shadows a private instance method");
        var plan = method(BeltLayout.class, "plan", BeltLayout.class, Level.class, BlockPos.class, Direction.class,
                BlockPos.class, Direction.class, List.class, GlobalPos.class, BlockPos.class, Direction.class,
                boolean.class, boolean.class);
        requireCalls(plan, 1, BeltLayout.class, "direction", Direction.class, Vec3.class, Direction.class);
        requireCalls(plan, 2, BeltData.class, "createAt", BeltData.class, BlockPos.class, Direction.class,
                BlockPos.class, Direction.class, List.class, boolean.class, double.class, double.class, Vec3.class, Vec3.class);
        var preview = method(BeltOutlineRenderer.class, "renderPlannedBelt", void.class, ClientLevel.class,
                Camera.class, PoseStack.class, MultiBufferSource.class, ItemStack.class, BlockHitResult.class,
                Direction.class, boolean.class);
        requireCalls(preview, 1, BeltItem.class, "getStoredMidpoints", List.class, ItemStack.class, Level.class);
        requireCalls(preview, 1, ConveyorNode.class, "hasOutputPort", boolean.class, Direction.class);
        requireCalls(preview, 2, ConveyorNode.class, "isPortUsed", boolean.class, Direction.class);
    }

    private static MethodNode method(Class<?> owner, String name, Class<?> result, Class<?>... params) {
        var node = new ClassNode();
        try (var bytes = owner.getResourceAsStream(owner.getSimpleName() + ".class")) {
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (IOException ex) {
            throw new AssertionError(ex);
        }
        var desc = MethodType.methodType(result, params).descriptorString();
        return node.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing SolarFlare target " + owner.getName() + "." + name + desc));
    }

    private static void requireCalls(MethodNode method, int minimum, Class<?> owner, String name,
                                     Class<?> result, Class<?>... params) {
        var desc = MethodType.methodType(result, params).descriptorString();
        int count = 0;
        for (var instruction : method.instructions)
            if (instruction instanceof MethodInsnNode call && call.owner.equals(owner.getName().replace('.', '/'))
                    && call.name.equals(name) && call.desc.equals(desc)) count++;
        if (count < minimum) throw new AssertionError("SolarFlare needs " + minimum + " calls to "
                + name + desc + " in " + method.name + ", found " + count);
    }
}
