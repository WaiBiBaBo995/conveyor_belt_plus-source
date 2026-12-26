package pureneko.conveyor_belt_plus.blocks;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import pureneko.conveyor_belt_plus.registry.BlockEntitiesContent;

/** A passive brace, or a one-in, one-out free endpoint. No local cargo buffer. */
public final class ConveyorSupportBlockEntity extends ConveyorSplitterBlockEntity {
    // Matching client/server iteration chooses the same brace on a shared crossing.
    private final Set<BeltLink.Key> crossing = new LinkedHashSet<>();

    public ConveyorSupportBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntitiesContent.SUPPORT.get(), pos, state);
    }

    @Override public void dropContent(Level world, BlockPos pos) {
        BeltRemoval.lostAnchor(world, this);
    }

    private SupportPose pose;
    private ChuteBlockEntity.BeltData poseRoute;
    private Direction dockFace;
    private long poseTick = Long.MIN_VALUE;

    /** Reuse the frame until the actual route object changes, including after a cut or reload. */
    public SupportPose pose() {
        if (level == null) return SupportPose.create(worldPosition, facing(), null);
        if (pose == null || poseTick != level.getGameTime()) {
            var path = path();
            var dock = dock();
            var face = dock == null ? null : dock.getOwnFacing();
            if (pose == null || path != poseRoute || dockFace != face) {
                poseRoute = path;
                dockFace = face;
                pose = SupportPose.create(worldPosition, facing(), path);
                if (face != null) pose = pose.dock(worldPosition, face, path);
            }
            poseTick = level.getGameTime();
        }
        return pose;
    }

    private ChuteBlockEntity.BeltData path() {
        for (var key : crossing) {
            var owner = ConveyorNodeUtil.route(level, key.owner(), key.port());
            var link = owner == null ? null : owner.link(key.port());
            if (link == null || !link.mounts().braces().contains(worldPosition)) continue;
            var access = owner.pickupAccess(key.port());
            if (access != null && access.data() != null) return access.data();
        }
        if (hasOutgoing()) return getRoutes().iterator().next().getBeltData();
        if (hasIncoming()) {
            var input = inputs().entrySet().iterator().next();
            return incomingPath(input.getValue(), input.getKey());
        }
        if (level.getBlockEntity(worldPosition) instanceof ChuteBlockEntity chute && chute.support() == this) {
            if (chute.getBeltData() != null) return chute.getBeltData();
            for (var input : chute.inputs().entrySet()) return incomingPath(input.getValue(), input.getKey());
        }
        return null;
    }

    private ChuteBlockEntity.BeltData incomingPath(BlockPos source, Direction port) {
        var key = BeltLink.input(level, source, worldPosition, port);
        if (key == null) return null;
        var owner = ConveyorNodeUtil.route(level, key.owner(), key.port());
        var access = owner == null ? null : owner.pickupAccess(key.port());
        return access == null ? null : access.data();
    }

    public Direction facing() { return getBlockState().getValue(HorizontalDirectionalBlock.FACING); }

    boolean terminal() { return hasIncoming() && !hasOutgoing() && crossing.isEmpty(); }

    private ChuteBlockEntity dock() {
        return terminal() && level != null && level.getBlockEntity(worldPosition) instanceof ChuteBlockEntity chute
                && chute.support() == this && chute.docked() && chute.freeForDock() ? chute : null;
    }

    @Override public boolean isPortUsed(Direction port) {
        if (super.isPortUsed(port)) return true;
        return level != null && level.getBlockEntity(worldPosition) instanceof ChuteBlockEntity chute
                && chute.support() == this && (chute.outgoingBeltTier(port) != 0 || chute.inputs().containsKey(port));
    }

    public boolean anchored() { return hasIncoming() || hasOutgoing(); }

    public Direction continuation(Direction fallback) {
        if (hasOutgoing()) return getRoutes().iterator().next().getPort();
        return hasIncoming() ? inputs().keySet().iterator().next().getOpposite() : fallback;
    }

    @Override public boolean hasInputPort(Direction port) {
        return !hasIncoming() || hasInputOn(port);
    }

    @Override public boolean hasOutputPort(Direction port) {
        return !hasOutgoing() || outgoingBeltTier(port) > 0;
    }

    @Override public boolean acceptFromBelt(ItemStack stack, Direction port) {
        var chute = dock();
        return chute != null && hasInputOn(port)
                ? chute.acceptFromBelt(stack, chute.getOwnFacing()) : forward(stack, port);
    }

    @Override public boolean acceptPartialFromBelt(ItemStack stack, Direction port) {
        if (!acceptFromBelt(stack, port)) return false;
        stack.setCount(0);
        return true;
    }

    public void index(BeltLink.Key key, boolean attach) {
        if (attach ? crossing.add(key) : crossing.remove(key)) {
            poseTick = Long.MIN_VALUE;
            setChanged();
            if (level instanceof net.minecraft.server.level.ServerLevel server) server.getChunkSource().blockChanged(worldPosition);
        }
    }

    /** Keep unloaded references until they can be verified. Never guess that a brace is exclusive. */
    public Set<BeltLink.Key> crossingLinks() {
        if (level != null && !level.isClientSide && crossing.removeIf(key -> {
            if (!level.hasChunkAt(key.owner())) return false;
            var link = key.resolve(level);
            return link == null || !link.mounts().braces().contains(worldPosition);
        })) setChanged();
        return Set.copyOf(crossing);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registry) {
        super.saveAdditional(tag, registry);
        if (crossing.isEmpty()) return;
        var list = new ListTag();
        for (var key : crossing) {
            var entry = new CompoundTag();
            entry.putLong("pos", key.owner().asLong());
            entry.putByte("port", (byte) key.port().get3DDataValue());
            list.add(entry);
        }
        tag.put("crossing", list);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registry) {
        super.loadAdditional(tag, registry);
        poseTick = Long.MIN_VALUE;
        crossing.clear();
        for (var raw : tag.getList("crossing", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) raw;
            crossing.add(new BeltLink.Key(BlockPos.of(entry.getLong("pos")),
                    Direction.from3DDataValue(entry.getByte("port"))));
        }
    }
}
