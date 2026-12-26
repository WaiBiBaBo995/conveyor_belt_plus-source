package pureneko.conveyor_belt_plus.blocks;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import pureneko.conveyor_belt_plus.util.BeltLayout;
import pureneko.conveyor_belt_plus.util.FluidPackets;

/**
 * The chute remains the real block entity, owning one optional stand. Moving a
 * route changes only its local owner. The far port, curve, construction receipt,
 * cargo and progress all keep their identity.
 */
public final class SharedSupport {
    private SharedSupport() {}

    public static boolean hitSupport(UseOnContext context) {
        return hitSupport(context.getLevel(), context.getClickedPos(), context.getClickLocation());
    }

    public static boolean hitSupport(BlockGetter world, BlockPos pos, Vec3 hit) {
        var state = world.getBlockState(pos);
        if (state.getBlock() instanceof ConveyorSupportBlock) return true;
        if (!(state.getBlock() instanceof ChuteBlock) || !state.getValue(ChuteBlock.SUPPORTED)) return false;
        var point = hit.subtract(Vec3.atLowerCornerOf(pos));
        return ChuteBlock.faceShape(state).toAabbs().stream().noneMatch(box -> box.inflate(.001).contains(point));
    }

    /** Pick the closest visible part for the vanilla selection outline. */
    static VoxelShape selection(Player player, BlockPos pos, VoxelShape chute, VoxelShape stand) {
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
        var a = chute.clip(eye, end, pos);
        var b = stand.clip(eye, end, pos);
        if (a == null && b == null) return net.minecraft.world.phys.shapes.Shapes.or(chute, stand);
        return b != null && (a == null || eye.distanceToSqr(b.getLocation()) < eye.distanceToSqr(a.getLocation())) ? stand : chute;
    }

    /** Prefer the explicitly clicked device face, otherwise seek a neighbour of a free end. */
    public static BlockState placement(BlockPlaceContext context, BlockState state) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var old = world.getBlockState(pos);
        if (state.getBlock() instanceof ConveyorSupportBlock && old.getBlock() instanceof ChuteBlock)
            return old.setValue(ChuteBlock.SUPPORTED, true);
        if (!(state.getBlock() instanceof ChuteBlock) || !(old.getBlock() instanceof ConveyorSupportBlock)) return state;
        Direction face = context.getClickedFace();
        if (!BeltLayout.isDevice(world, pos.relative(face.getOpposite()), face)) {
            face = state.getValue(ChuteBlock.FACING);
            var stand = ConveyorNodeUtil.support(world, pos);
            var preferred = stand == null || !stand.terminal() ? face : stand.inputs().keySet().iterator().next();
            if (BeltLayout.isDevice(world, pos.relative(preferred.getOpposite()), preferred)) face = preferred;
            else if (!BeltLayout.isDevice(world, pos.relative(face.getOpposite()), face)) {
                for (var side : Direction.values()) {
                    if (BeltLayout.isDevice(world, pos.relative(side.getOpposite()), side)) {
                        face = side;
                        break;
                    }
                }
            }
        }
        return state.setValue(ChuteBlock.FACING, face).setValue(ChuteBlock.SUPPORTED, true);
    }

    public static void installed(BlockPlaceContext context, ConveyorSupportBlockEntity old) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        if (!(world.getBlockEntity(pos) instanceof ChuteBlockEntity chute)) return;
        // Do not retain the former world entity; Minecraft has marked it removed.
        var state = old == null ? BeltLayout.support(context.getHorizontalDirection().getOpposite()) : old.getBlockState();
        var stand = new ConveyorSupportBlockEntity(pos, state);
        stand.setLevel(world);
        if (old != null) stand.loadWithComponents(old.saveWithoutMetadata(world.registryAccess()), world.registryAccess());
        chute.setSupport(stand);
    }

    private static boolean transferable(ChuteBlockEntity chute, ConveyorNode owner, Direction port) {
        var access = owner.pickupAccess(port);
        if (access == null) return false;
        if (owner instanceof ChuteBlockEntity source && source.getKind() != ChuteKind.UNIVERSAL
                && !chute.getKind().supports(source.getKind() == ChuteKind.FLUID)) return false;
        for (var packet : access.items())
            if (!chute.getKind().supports(FluidPackets.isPacket(packet.stack))) return false;
        return true;
    }

    private static boolean copyOutput(ConveyorNode source, ConveyorNode target, Direction port) {
        var link = source.link(port);
        var cargo = source.pickupAccess(port);
        if (link == null || cargo == null) return false;
        var receipt = link.mounts();
        if (receipt.shape() == null && cargo.data() != null) receipt = receipt.withShape(cargo.data());
        if (!target.connectPlanned(port, link.target(), link.inlet(), List.of(), link.tier(), receipt)) return false;
        for (var packet : cargo.items()) target.retainCargo(port, packet.progress, packet.stack);
        return true;
    }

    /** The interface has one port. Claim an aligned output or an available, compatible input. */
    private static void removeStand(Level world, ChuteBlockEntity chute, ConveyorSupportBlockEntity stand) {
        var port = chute.getOwnFacing();
        if (chute.freeForDock()) {
            if (stand.outgoingBeltTier(port) > 0 && transferable(chute, stand, port)) {
                chute.setSupport(null);
                if (copyOutput(stand, chute, port)) stand.forgetTransferredOutput(port);
                chute.setSupport(stand);
            }
            if (chute.freeForDock() && !stand.inputs().isEmpty()) {
                var input = stand.inputs().entrySet().iterator().next();
                var key = BeltLink.input(world, input.getValue(), stand.getBlockPos(), input.getKey());
                var source = key == null ? null : ConveyorNodeUtil.route(world, key.owner(), key.port());
                if (!world.hasChunkAt(input.getValue()) || source != null && transferable(chute, source, key.port())) {
                    stand.disconnectInput(input.getKey(), input.getValue());
                    chute.adoptInput(input.getKey(), input.getValue());
                }
            }
        }
        stand.dropContent(world, stand.getBlockPos());
        chute.setSupport(null);
    }

    private static boolean removeChute(Level world, BlockPos pos, ChuteBlockEntity chute, ConveyorSupportBlockEntity stand) {
        boolean transfer = !stand.anchored();
        chute.setSupport(null);
        boolean retained = false;
        if (transfer && !chute.inputs().isEmpty()) {
            var input = chute.inputs().entrySet().iterator().next();
            stand.connectIncoming(input.getKey(), input.getValue());
            retained = stand.hasInputOn(input.getKey());
        } else if (transfer && chute.getTarget() != null) {
            retained = copyOutput(chute, stand, chute.getOwnFacing());
        }
        if (!retained) chute.dropContent(world, pos);
        if (!world.setBlockAndUpdate(pos, stand.getBlockState())) {
            chute.setSupport(stand);
            return false;
        }
        if (world.getBlockEntity(pos) instanceof ConveyorSupportBlockEntity restored) {
            restored.loadWithComponents(stand.saveWithoutMetadata(world.registryAccess()), world.registryAccess());
            restored.setChanged();
            world.sendBlockUpdated(pos, restored.getBlockState(), restored.getBlockState(), 3);
        }
        return true;
    }

    static BlockHitResult targetedPart(Player player, BlockPos pos) {
        var hit = player.pick(player.blockInteractionRange(), 1, false);
        return hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK
                && block.getBlockPos().equals(pos) ? block : null;
    }

    static boolean destroy(Level world, BlockPos pos, BlockState state, Player player) {
        // The client cannot predict the nested NBT or the route handoff. Wait for the server's state.
        if (world.isClientSide || !(world.getBlockEntity(pos) instanceof ChuteBlockEntity chute)
                || chute.support() == null) return false;
        var hit = targetedPart(player, pos);
        if (hit == null) return false;
        var stand = chute.support();
        if (!hitSupport(world, pos, hit.getLocation())) return removeChute(world, pos, chute, stand);
        removeStand(world, chute, stand);
        return world.setBlockAndUpdate(pos, state.setValue(ChuteBlock.SUPPORTED, false));
    }
}
