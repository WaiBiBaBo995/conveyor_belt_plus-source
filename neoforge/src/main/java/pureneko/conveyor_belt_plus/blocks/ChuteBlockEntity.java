package pureneko.conveyor_belt_plus.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import pureneko.conveyor_belt_plus.registry.BlockContent;
import pureneko.conveyor_belt_plus.registry.BlockEntitiesContent;
import pureneko.conveyor_belt_plus.neoforge.ConveyorItemApi;
import pureneko.conveyor_belt_plus.client.renderers.ChuteBeltRenderer;
import pureneko.conveyor_belt_plus.util.BeltTiers;
import pureneko.conveyor_belt_plus.util.BeltTransport;
import pureneko.conveyor_belt_plus.util.ProgressAnimation;
import pureneko.conveyor_belt_plus.util.BeltVisualState;
import pureneko.conveyor_belt_plus.blocks.BeltPickup.Access;
import pureneko.conveyor_belt_plus.client.BeltRenderClock;
import pureneko.conveyor_belt_plus.util.TransportStacks;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import pureneko.conveyor_belt_plus.filter.FilterRule;
import pureneko.conveyor_belt_plus.util.SplineUtil;
import pureneko.conveyor_belt_plus.util.SplineUtil.ArcLengthPath;
import pureneko.conveyor_belt_plus.util.ExtractionSide;
import pureneko.conveyor_belt_plus.util.FluidPackets;
import pureneko.conveyor_belt_plus.neoforge.ConveyorFluidApi;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import pureneko.conveyor_belt_plus.util.RedstoneControl;
import java.util.*;

public class ChuteBlockEntity extends BlockEntity implements BlockEntityTicker<ChuteBlockEntity>, ConveyorNode {

    // everything in this section is synced to the client
    private BlockPos target;
    private Direction targetFacing = Direction.NORTH;
    private List<BlockPos> midPoints = new ArrayList<>();
    // items that are in transit, and not in the queue yet. Key is the progress [0-1] along the current path;
    // first = at begin of transit path, near extraction point. Last = near target.
    private final Deque<BeltItem> movingItems = new ArrayDeque<>();

    // this is calculated on both the client and server
    private BeltData beltData;

    // used to check if a belt is used as target. Periodically updated on belt ends from the belt starts.
    private long lastTargetedTime;
    private BlockPos sourceBeltPos;
    private Direction adoptedInlet;
    private ConveyorSupportBlockEntity support;
    // An independent chute on a through stand must not start diverting traffic after a cut.
    private boolean terminalDock;
    boolean docked() { return terminalDock && support != null && support.terminal(); }

    @Nullable public ConveyorSupportBlockEntity support() { return support; }
    void setSupport(@Nullable ConveyorSupportBlockEntity value) {
        support = value;
        terminalDock = value != null && value.terminal();
        if (support != null && level != null) support.setLevel(level);
        syncSettings();
    }

    @Override public void setLevel(Level world) {
        super.setLevel(world);
        if (support != null) support.setLevel(world);
    }

    private Direction inlet() { return adoptedInlet == null ? getOwnFacing() : adoptedInlet; }
    void adoptInput(Direction port, BlockPos source) {
        adoptedInlet = port;
        markTargeted(source);
    }

    boolean freeForDock() { return target == null && sourceBeltPos == null; }
    private BeltMounts mounts = BeltMounts.LEGACY;
    private int beltTier = BeltTiers.STANDARD;

    private long nextItemId;
    private final BeltVisualState visualState = new BeltVisualState();
    private final ChuteSettings itemSettings = new ChuteSettings();
    private final ChuteSettings fluidSettings = new ChuteSettings();
    private boolean nextFluid;
    private long filterRevision;

    public ChuteKind getKind() {
        return getBlockState().getBlock() instanceof ChuteBlock chute ? chute.getKind() : ChuteKind.ITEM;
    }
    public boolean defaultFluid() { return getKind() == ChuteKind.FLUID; }
    private ChuteSettings settings(boolean fluid) { return fluid ? fluidSettings : itemSettings; }

    // client only data, used for rendering
    public ChuteBeltRenderer.Quad[] renderedModel;

    private boolean urgentBeltSync;
    private boolean networkDirty = false;

    public ChuteBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntitiesContent.CHUTE_BLOCK.get(), pos, state);
    }

    @Override
    public void tick(Level world, BlockPos pos, BlockState state, ChuteBlockEntity blockEntity) {
        if (world == null) return;
        if (support != null && support.anchored())
            support.tick(world, pos, support.getBlockState(), support);
        updateRedstoneSignal(); // Receiving interfaces also need edge detection, before the no-outgoing early return.

        if (target == null) {
            if (!world.isClientSide && !movingItems.isEmpty()) {
                dropContent(world, pos);
            }
            return;
        }

        if (!world.hasChunkAt(target) || midPoints.stream().anyMatch(point -> !world.hasChunkAt(point))) {
            if (!world.isClientSide) {
                boolean wasMoving = visualState.step(world.getGameTime() - 1) > 0;
                visualState.advance(0, world.getGameTime());
                networkDirty |= wasMoving;
                if (networkDirty && world instanceof ServerLevel server) {
                    server.getChunkSource().blockChanged(pos);
                    networkDirty = false;
                }
            }
            return;
        }

        if (mounts == BeltMounts.LEGACY && !world.isClientSide && !midPoints.isEmpty()
                && midPoints.stream().allMatch(p -> ConveyorNodeUtil.support(world, p) != null)) {
            installMounts(getOwnFacing(), BeltMounts.capture(world, 1, midPoints, midPoints));
        }
        if (beltData == null) {
            beltData = BeltData.create(this);
            if (world instanceof ServerLevel serverWorld)
                serverWorld.getChunkSource().blockChanged(pos);
        }

        if (beltData == null) {
            if (!world.isClientSide) {
                // A route can become invalid after a support changes. Treat it as a broken belt
                // instead of allowing a malformed spline to remain rendered.
                dropContent(world, pos);
            }
            target = null;
            midPoints = new ArrayList<>();
            setChanged();
            return;
        }

        if (world.isClientSide) return;

        moveItemsOnBelt();
        loadItemsOnBelt();

        // refresh target
        if (world.getGameTime() % 19 == 0)
            assignTargetState(world);

        if (networkDirty && (urgentBeltSync || Math.floorMod(world.getGameTime() + pos.asLong(), 2) == 0)
                && world instanceof ServerLevel serverWorld) {
            urgentBeltSync = false;
            serverWorld.getChunkSource().blockChanged(pos);
            networkDirty = false;
        }

    }

    @Override public BeltLink link(Direction port) {
        return outgoingBeltTier(port) == 0 ? null :
                new BeltLink(new BeltLink.Key(worldPosition, port), target, targetFacing, beltTier, mounts);
    }

    @Override public Map<Direction, BlockPos> inputs() {
        return sourceBeltPos == null ? Map.of() : Map.of(inlet(), sourceBeltPos);
    }

    public BeltPaint getBeltPaint() { return mounts.paint(); }

    @Override public void setBeltPaint(Direction port, BeltPaint paint) {
        if (outgoingBeltTier(port) == 0 || paint.equals(mounts.paint())) return;
        mounts = mounts.withPaint(paint);
        renderedModel = null;
        syncSettings();
    }

    @Override public void installMounts(Direction port, BeltMounts receipt) {
        if (outgoingBeltTier(port) == 0) return;
        mounts = receipt;
        link(port).index(level, true);
        syncSettings();
    }

    @Override public void detach(Direction port, java.util.function.Consumer<ItemStack> refund) {
        var link = link(port);
        if (link == null || level == null || level.isClientSide) return;
        target = null;
        midPoints = List.of();
        mounts = BeltMounts.LEGACY;
        beltData = null;
        renderedModel = null;
        link.release(level, movingItems, refund);
        movingItems.clear();
        syncSettings();
    }

    public void dropContent(Level world, BlockPos pos) {
        if (world.isClientSide) return;
        if (sourceBeltPos != null)
            ConveyorNodeUtil.disconnectSource(world, sourceBeltPos, worldPosition, inlet());
        sourceBeltPos = null;
        adoptedInlet = null;
        lastTargetedTime = 0;
        detach(getOwnFacing(), stack -> TransportStacks.drop(world, pos, stack));
        for (var item : movingItems) TransportStacks.drop(world, pos, item.stack);
        movingItems.clear();
        syncSettings();
    }

    // notifies the belt end entity that the current entity is the sender to it
    private void assignTargetState(Level world) {
        var beltTarget = ConveyorNodeUtil.inlet(world, target, targetFacing);
        if (beltTarget != null && beltTarget.hasInputPort(targetFacing)) {
            beltTarget.markTargeted(worldPosition);
        } else {
            detach(getOwnFacing(), stack -> TransportStacks.drop(world, worldPosition, stack));
        }
    }

    private void moveItemsOnBelt() {
        int previousSize = movingItems.size();
        boolean previouslyMoving = visualState.step(level.getGameTime() - 1) > 0;
        var step = BeltTransport.tickWithMotion(movingItems, beltData.totalLength(), BeltTiers.speed(beltTier),
                packet -> ConveyorNodeUtil.accept(level, target, targetFacing, packet.stack));
        urgentBeltSync |= previousSize != movingItems.size() || previouslyMoving != (step.distanceMoved() > 0)
                || step.changed() && step.distanceMoved() == 0;
        visualState.advance(step.distanceMoved(), level.getGameTime());
        if (step.changed()) {
            networkDirty = true;
            setChanged();
        }
    }

    private void loadItemsOnBelt() {
        int interval = (int) (20 / (0.8f * BeltTiers.speed(beltTier))) + 1;
        if ((level.getGameTime() + worldPosition.asLong()) % interval != 0
                || !BeltTransport.canLoad(movingItems, beltData.totalLength())) return;
        // Universal interfaces alternate after successful transfers so neither domain starves.
        if (tryLoad(nextFluid)) nextFluid = !nextFluid;
        else tryLoad(!nextFluid);
    }

    private boolean tryLoad(boolean fluid) {
        if (!getKind().supports(fluid)) return false;
        var config = settings(fluid);
        if (!config.redstone.allowsTransfer()) return false;
        int mask = getEffectiveExtractionSides(fluid);
        var containerPos = worldPosition.relative(getOwnFacing().getOpposite());
        for (int attempt = 0; attempt < 6; attempt++) {
            int index = (config.nextSide + attempt) % 6;
            var side = ExtractionSide.byId(index);
            if (!side.selected(mask)) continue;
            ItemStack extracted = ItemStack.EMPTY;
            if (fluid) {
                var source = ConveyorFluidApi.find(level, containerPos, side.direction(getOwnFacing()));
                if (source == null) continue;
                for (int tank = 0; tank < source.getTanks(); tank++) {
                    var available = source.getFluidInTank(tank).copy();
                    if (available.isEmpty() || !allowsFluid(available)) continue;
                    available.setAmount(Math.min(available.getAmount(), ConveyorConfig.fluidAmount(getChuteTier())));
                    var simulated = source.drain(available, FluidAction.SIMULATE);
                    if (simulated.isEmpty() || !allowsFluid(simulated)) continue;
                    var drained = source.drain(simulated, FluidAction.EXECUTE);
                    if (!drained.isEmpty()) { extracted = FluidPackets.create(drained); break; }
                }
            } else {
                var source = ConveyorItemApi.find(level, containerPos, side.direction(getOwnFacing()));
                if (source == null) continue;
                extracted = source.extractBatch(ConveyorConfig.chuteItems(getChuteTier()), this::allowsItem);
            }
            if (!extracted.isEmpty()) {
                config.nextSide = (index + 1) % 6;
                movingItems.addFirst(new BeltItem(nextItemId++, extracted));
                urgentBeltSync = true;
                config.redstone.transferred();
                setChanged();
                networkDirty = true;
                return true;
            }
        }
        return false;
    }

    public int getChuteTier() {
        return getBlockState().getBlock() instanceof ChuteBlock chute ? chute.getTier() : 1;
    }

    public int getFilterSlotCount() { return getFilterSlotCount(defaultFluid()); }
    public int getFilterSlotCount(boolean fluid) {
        return fluid ? ConveyorConfig.fluidFilters(getChuteTier()) : ConveyorConfig.chuteFilters(getChuteTier());
    }
    public ItemStack getFilter(int slot) { return getRule(slot).icon(); }
    public FilterRule getRule(int slot) { return getRule(defaultFluid(), slot); }
    public FilterRule getRule(boolean fluid, int slot) {
        return slot >= 0 && slot < getFilterSlotCount(fluid) ? settings(fluid).filters.get(slot) : FilterRule.EMPTY;
    }
    public long getFilterRevision() { return filterRevision; }
    public ChuteConfiguration.Result pasteConfiguration(ChuteConfiguration copy) {
        if (!(level instanceof ServerLevel)) throw new IllegalStateException("Only the server may paste a configuration");
        var items = getKind().supports(false) ? copy.items().orElse(null) : null;
        var fluids = getKind().supports(true) ? copy.fluids().orElse(null) : null;
        if (items == null && fluids == null) return ChuteConfiguration.Result.INCOMPATIBLE;
        if (items != null && items.used() > getFilterSlotCount(false)) return ChuteConfiguration.Result.TOO_MANY_ITEMS;
        if (fluids != null && fluids.used() > getFilterSlotCount(true)) return ChuteConfiguration.Result.TOO_MANY_FLUIDS;
        // Resolve every marker in the destination registry before changing either domain.
        var itemRules = items == null ? null : items.decode(false, getFilterSlotCount(false), level.registryAccess());
        var fluidRules = fluids == null ? null : fluids.decode(true, getFilterSlotCount(true), level.registryAccess());
        if (items != null) itemSettings.paste(items, itemRules);
        if (fluids != null) fluidSettings.paste(fluids, fluidRules);
        settingsChanged();
        return items == null ? ChuteConfiguration.Result.FLUIDS
                : fluids == null ? ChuteConfiguration.Result.ITEMS : ChuteConfiguration.Result.BOTH;
    }
    public int getExtractionSides() { return getExtractionSides(defaultFluid()); }
    public int getExtractionSides(boolean fluid) { return settings(fluid).sides; }
    public int getEffectiveExtractionSides() { return getEffectiveExtractionSides(defaultFluid()); }
    public int getEffectiveExtractionSides(boolean fluid) {
        return ConveyorConfig.extractionSidesEnabled() ? settings(fluid).sides : ExtractionSide.DEFAULT_MASK;
    }
    public void setExtractionSides(int mask) { setExtractionSides(defaultFluid(), mask); }
    public void setExtractionSides(boolean fluid, int mask) {
        if (level != null && level.isClientSide || !getKind().supports(fluid) || !ExtractionSide.validMask(mask)) return;
        var config = settings(fluid);
        if (config.sides == mask) return;
        config.sides = mask;
        config.nextSide = 0;
        syncSettings();
    }
    public RedstoneControl.Mode getRedstoneMode() { return getRedstoneMode(defaultFluid()); }
    public RedstoneControl.Mode getRedstoneMode(boolean fluid) { return settings(fluid).redstone.mode(); }
    public void setRedstoneMode(RedstoneControl.Mode mode) { setRedstoneMode(defaultFluid(), mode); }
    public void setRedstoneMode(boolean fluid, RedstoneControl.Mode mode) {
        if (level != null && level.isClientSide || !getKind().supports(fluid) || settings(fluid).redstone.mode() == mode) return;
        settings(fluid).redstone.setMode(mode, level != null && level.hasNeighborSignal(worldPosition));
        syncSettings();
    }
    public void updateRedstoneSignal() {
        if (level == null || level.isClientSide) return;
        boolean powered = level.hasNeighborSignal(worldPosition);
        if (itemSettings.redstone.sample(powered) | fluidSettings.redstone.sample(powered)) setChanged();
    }
    public boolean isWhitelistMode() { return isWhitelistMode(defaultFluid()); }
    public boolean isWhitelistMode(boolean fluid) { return settings(fluid).whitelist; }
    public void setWhitelistMode(boolean whitelist) { setWhitelistMode(defaultFluid(), whitelist); }
    public void setWhitelistMode(boolean fluid, boolean whitelist) {
        if (level != null && level.isClientSide || !getKind().supports(fluid) || settings(fluid).whitelist == whitelist) return;
        settings(fluid).whitelist = whitelist;
        settingsChanged();
    }
    public void setRule(int slot, FilterRule rule) { setRule(defaultFluid(), slot, rule); }
    public void setRule(boolean fluid, int slot, FilterRule rule) {
        if (level != null && level.isClientSide || !getKind().supports(fluid)) return;
        if (!rule.isEmpty() && fluid != rule.isFluidRule()) throw new IllegalArgumentException("Rule belongs to another transport domain");
        if (!settings(fluid).filters.set(slot, getFilterSlotCount(fluid), rule)) return;
        settingsChanged();
    }
    private void settingsChanged() {
        filterRevision++;
        syncSettings();
    }
    private void syncSettings() {
        setChanged();
        networkDirty = true;
        if (level instanceof ServerLevel serverWorld) serverWorld.getChunkSource().blockChanged(worldPosition);
    }
    public boolean allowsFluid(FluidStack stack) {
        if (stack.isEmpty() || !getKind().supports(true)) return false;
        return fluidSettings.filters.allows(FluidPackets.create(stack), getFilterSlotCount(true), fluidSettings.whitelist);
    }
    public boolean allowsItem(ItemStack stack) {
        if (stack.isEmpty() || FluidPackets.isPacket(stack) || !getKind().supports(false)) return false;
        boolean matched = false;
        for (int i = 0; i < getFilterSlotCount(false); i++) {
            var rule = itemSettings.filters.get(i);
            if (rule.isEmpty()) continue;
            Boolean ftb = rule.kind() == FilterRule.Kind.COMPONENTS && ModList.get().isLoaded("ftbfiltersystem")
                    ? pureneko.conveyor_belt_plus.compat.FtbFilters.matches(rule.prototype(), stack) : null;
            if (ftb != null ? ftb : rule.matches(stack)) { matched = true; break; }
        }
        return itemSettings.whitelist == matched;
    }

    @Override
    protected void saveAdditional(CompoundTag nbt, HolderLookup.Provider registryLookup) {
        super.saveAdditional(nbt, registryLookup);
        if (target != null)
            nbt.putLong("target", target.asLong());
        nbt.putByte("targetFacing", (byte) targetFacing.get3DDataValue());

        if (!midPoints.isEmpty()) {
            var midpointsArray = midPoints.stream().map(BlockPos::asLong).toList();
            nbt.putLongArray("midpoints", midpointsArray);
        }

        itemSettings.write(nbt, registryLookup); // Keep legacy item fields at the root.
        var fluidTag = new CompoundTag();
        fluidSettings.write(fluidTag, registryLookup);
        nbt.put("fluidSettings", fluidTag);
        nbt.putBoolean("nextFluid", nextFluid);
        nbt.putInt("beltTier", beltTier);
        if (sourceBeltPos != null) nbt.putLong("sourceBeltPos", sourceBeltPos.asLong());
        if (adoptedInlet != null) nbt.putByte("adoptedInlet", (byte) adoptedInlet.get3DDataValue());
        if (support != null) {
            var data = support.saveWithoutMetadata(registryLookup);
            data.putBoolean("terminalDock", terminalDock);
            data.putByte("standFacing", (byte) support.facing().get3DDataValue());
            nbt.put("stand", data);
        }
        nbt.putBoolean("explicitEndpoints", true);
        if (target != null && mounts != BeltMounts.LEGACY) mounts.write(nbt);
        nbt.putLong("lastTargetedTime", lastTargetedTime);

        var positionsList = new ListTag();
        for (var item : movingItems) positionsList.add(item.write(registryLookup, "a", "b"));
        nbt.put("moving", positionsList);
        nbt.putLong("nextItemId", nextItemId);
        nbt.putLong("snapshotTick", level == null ? 0 : level.getGameTime());
        nbt.putDouble("beltDistance", visualState.distance());
        nbt.putDouble("beltStep", level == null ? 0 : visualState.snapshotStep(level.getGameTime()));
    }

    @Override
    protected void loadAdditional(CompoundTag nbt, HolderLookup.Provider registryLookup) {
        super.loadAdditional(nbt, registryLookup);
        itemSettings.read(nbt, registryLookup);
        fluidSettings.read(nbt.getCompound("fluidSettings"), registryLookup);
        nextFluid = nbt.getBoolean("nextFluid");

        sourceBeltPos = nbt.contains("sourceBeltPos") ? BlockPos.of(nbt.getLong("sourceBeltPos")) : null;
        adoptedInlet = nbt.contains("adoptedInlet") ? Direction.from3DDataValue(nbt.getByte("adoptedInlet")) : null;
        if (nbt.contains("stand", Tag.TAG_COMPOUND)) {
            var data = nbt.getCompound("stand");
            terminalDock = data.getBoolean("terminalDock");
            var facing = Direction.from3DDataValue(data.getByte("standFacing"));
            if (support == null || support.facing() != facing) {
                support = new ConveyorSupportBlockEntity(worldPosition, pureneko.conveyor_belt_plus.util.BeltLayout.support(facing));
                if (level != null) support.setLevel(level);
            }
            support.loadWithComponents(data, registryLookup);
        } else support = null;
        var previousShape = mounts.shape();
        var previousPaint = mounts.paint();
        mounts = BeltMounts.read(nbt);
        if (!previousPaint.equals(mounts.paint())) renderedModel = null;
        lastTargetedTime = nbt.getLong("lastTargetedTime");
        var oldTarget = target;
        var oldFacing = targetFacing;
        var oldMidpoints = midPoints;
        target = nbt.contains("target") ? BlockPos.of(nbt.getLong("target")) : null;
        if (!nbt.getBoolean("explicitEndpoints")) {
            if (BlockPos.ZERO.equals(sourceBeltPos)) sourceBeltPos = null;
            if (BlockPos.ZERO.equals(target)) target = null;
        }
        targetFacing = nbt.contains("targetFacing", Tag.TAG_BYTE)
                ? Direction.from3DDataValue(nbt.getByte("targetFacing"))
                : getTargetFacing(target);
        if (targetFacing == null) targetFacing = getTargetFacing(target);

        var midPointsList = nbt.getLongArray("midpoints");
        midPoints = Arrays.stream(midPointsList).mapToObj(BlockPos::of).toList();

        beltTier = nbt.contains("beltTier", Tag.TAG_INT)
                ? BeltTiers.normalize(nbt.getInt("beltTier")) : BeltTiers.STANDARD;

        boolean sameRoute = Objects.equals(oldTarget, target) && oldFacing == targetFacing
                && oldMidpoints.equals(midPoints) && Objects.equals(previousShape, mounts.shape());
        if (!sameRoute) {
            movingItems.clear();
            visualState.restore(0);
        }
        long snapshotTick = nbt.getLong("snapshotTick");
        if (level != null && level.isClientSide)
            visualState.receive(nbt.getDouble("beltDistance"), nbt.getDouble("beltStep"),
                    snapshotTick, BeltRenderClock.now(level));
        else visualState.restore(nbt.getDouble("beltDistance"));
        BeltItem.readItems(movingItems, nbt.getList("moving", Tag.TAG_COMPOUND),
                registryLookup, level, "a", "b", snapshotTick, visualState);
        nextItemId = nbt.getLong("nextItemId");
        for (var item : movingItems) nextItemId = Math.max(nextItemId, item.id + 1);
        if (!sameRoute) {
            beltData = null;
            renderedModel = null;
        }
        if (level != null && beltData == null) beltData = BeltData.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registryLookup) {
        var base = super.getUpdateTag(registryLookup);
        saveAdditional(base, registryLookup);
        return base;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public BeltVisualState getVisualState() { return visualState; }

    public Iterable<BeltItem> getMovingItems() {
        return movingItems;
    }

    public BlockPos getTarget() {
        return target;
    }

    public BeltData getBeltData() {
        return beltData;
    }

    @Override public boolean insertOnBelt(Direction port, float progress, ItemStack stack) {
        if (support != null && support.outgoingBeltTier(port) > 0) return support.insertOnBelt(port, progress, stack);
        if (level == null || level.isClientSide || !BeltInsertion.validStack(stack)) return false;
        var access = pickupAccess(port);
        if (access == null || access.data() == null) return false;
        var offered = stack.copyWithCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
        if (!BeltTransport.insertAt(access.items(), access.data().totalLength(),
                new ChuteBlockEntity.BeltItem(progress, nextItemId, offered))) return false;
        nextItemId++;
        stack.shrink(offered.getCount());
        networkDirty = true;
        setChanged();
        if (level instanceof ServerLevel serverWorld) serverWorld.getChunkSource().blockChanged(worldPosition);
        return true;
    }

    @Override public BeltPickup.Access pickupAccess(Direction port) {
        if (support != null && support.outgoingBeltTier(port) > 0) return support.pickupAccess(port);
        return outgoingBeltTier(port) == 0 ? null : new BeltPickup.Access(beltData, beltTier, movingItems);
    }

    public Direction getOwnFacing() {
        return getBlockState().getValue(ChuteBlock.FACING);
    }

    @Override
    public boolean hasInputPort(Direction port) {
        return port == inlet();
    }

    @Override
    public boolean hasOutputPort(Direction port) {
        return port == getOwnFacing();
    }

    public int getBeltTier() {
        return beltTier;
    }

    @Override public int outgoingBeltTier(Direction port) {
        return hasOutputPort(port) && target != null ? beltTier : 0;
    }

    @Override public boolean upgradeOutgoingBelt(Direction port, int tier) {
        if (level == null || level.isClientSide || !pureneko.conveyor_belt_plus.util.TierUpgrade.isUpgrade(outgoingBeltTier(port), tier)) return false;
        beltTier = tier;
        networkDirty = true;
        setChanged();
        if (level instanceof ServerLevel serverWorld) serverWorld.getChunkSource().blockChanged(worldPosition);
        return true;
    }

    @Override
    public boolean isPortUsed(Direction port) {
        return isUsed();
    }

    @Override
    public void connectIncoming(Direction port, BlockPos source) {
        if (hasInputPort(port)) markTargeted(source);
    }

    @Override public void retainCargo(Direction port, float progress, ItemStack stack) {
        movingItems.addLast(new BeltItem(progress, nextItemId++, stack));
    }

    @Override public boolean connectPlanned(Direction port, BlockPos target, Direction targetPort,
                                             List<BlockPos> supports, int tier, BeltMounts receipt) {
        if (!hasOutputPort(port) || isPortUsed(port) || receipt.shape() == null) return false;
        this.target = target;
        targetFacing = targetPort;
        midPoints = List.copyOf(supports);
        beltTier = BeltTiers.normalize(tier);
        beltData = receipt.shape().path();
        renderedModel = null;
        visualState.restore(0);
        installMounts(port, receipt);
        return true;
    }

    @Override
    public boolean connectOutgoing(Direction port, BlockPos target, Direction targetPort,
                                   List<BlockPos> supports, int beltTier) {
        return hasOutputPort(port) && assignFromBeltItem(target, targetPort, supports, beltTier);
    }

    @Override
    public boolean acceptFromBelt(ItemStack stack, Direction port) {
        if (!hasInputPort(port) || stack.isEmpty() || level == null || level.isClientSide) return false;
        port = getOwnFacing(); // The device remains on its original face even for an adopted side entry.
        boolean fluid = FluidPackets.isPacket(stack);
        if (!getKind().supports(fluid)) return false;
        updateRedstoneSignal();
        var redstone = settings(fluid).redstone;
        if (!redstone.allowsTransfer()) return false;
        if (fluid) {
            var contents = FluidPackets.get(stack);
            if (!allowsFluid(contents)) return false;
            var tank = ConveyorFluidApi.find(level, worldPosition.relative(port.getOpposite()), port);
            if (tank == null) return false;
            int accepted = tank.fill(contents.copy(), FluidAction.EXECUTE);
            if (accepted <= 0) return false;
            contents.shrink(Math.min(accepted, contents.getAmount()));
            FluidPackets.set(stack, contents);
            if (redstone.transferred()) setChanged();
            return stack.isEmpty();
        }
        if (!allowsItem(stack)) return false;
        var targetInv = ConveyorItemApi.find(level, worldPosition.relative(port.getOpposite()), port);
        if (targetInv == null) return false;
        // Only the actual insertion consumes a pulse. A partially accepted packet stays at the end.
        int inserted = targetInv.insertBatch(stack);
        if (inserted <= 0) return false;
        if (redstone.transferred()) setChanged();
        if (inserted >= stack.getCount()) return true;
        stack.shrink(inserted);
        return false;
    }

    @Override
    public void markTargeted(BlockPos source) {
        if (level != null) {
            lastTargetedTime = level.getGameTime();
            sourceBeltPos = source;
            setChanged();
            // Receiving chutes do not tick an outgoing route; sync occupancy here for the preview.
            if (level instanceof ServerLevel serverWorld)
                serverWorld.getChunkSource().blockChanged(worldPosition);
        }
    }

    @Override
    public void disconnectOutgoingTo(BlockPos destination) {
        if (level != null && destination.equals(target))
            detach(getOwnFacing(), stack -> TransportStacks.drop(level, worldPosition, stack));
    }

    @Override
    public void disconnectIncomingFrom(BlockPos source) {
        if (!source.equals(sourceBeltPos)) return;
        sourceBeltPos = null;
        adoptedInlet = null;
        lastTargetedTime = 0;
        networkDirty = true;
        setChanged();
        if (level instanceof ServerLevel serverWorld)
            serverWorld.getChunkSource().blockChanged(worldPosition);
    }

    public boolean isUsed() {
        if (target != null || support != null && (docked() || support.hasInputOn(getOwnFacing())
                || support.outgoingBeltTier(getOwnFacing()) > 0)) return true;
        if (level == null || sourceBeltPos == null) return false;
        if (!level.hasChunkAt(sourceBeltPos) || level.getGameTime() - lastTargetedTime < 40) return true;
        return BeltLink.input(level, sourceBeltPos, worldPosition, inlet()) != null;
    }

    public boolean assignFromBeltItem(BlockPos target, Direction targetFacing,
                                      List<BlockPos> midpoints, int beltTier) {
        if (level == null || BeltData.create(level, worldPosition, getOwnFacing(), target, targetFacing,
                midpoints.stream().map(point -> new Tuple<>(point, ConveyorNodeUtil.support(level, point).facing())).toList(),
                true, ConveyorConfig.minimumBeltTurnRadius(), ConveyorConfig.minimumBeltAngle()) == null)
            return false;
        this.target = target;
        this.targetFacing = targetFacing;
        this.midPoints = List.copyOf(midpoints);
        this.mounts = BeltMounts.capture(level, 1, midpoints, midpoints);
        this.beltTier = BeltTiers.normalize(beltTier);
        visualState.restore(0);
        renderedModel = null;
        beltData = BeltData.create(this);
        networkDirty = true;
        this.setChanged();

        if (level instanceof ServerLevel serverWorld)
            serverWorld.getChunkSource().blockChanged(worldPosition);
        return true;
    }

    public List<Tuple<BlockPos, Direction>> getMidPointsWithTangents() {
        return mounts.guides(level, midPoints);
    }

    private Direction getTargetFacing(BlockPos target) {
        var node = level == null || target == null ? null : ConveyorNodeUtil.get(level, target);
        return node instanceof ChuteBlockEntity chute ? chute.getOwnFacing() : Direction.NORTH;
    }

    public static class BeltItem implements BeltTransport.Packet {
        public float progress;
        public final long id;
        public final ItemStack stack;
        private float previousProgress;
        private double bornTick = Double.NEGATIVE_INFINITY;
        private double retiredTick = Double.POSITIVE_INFINITY;
        private final ProgressAnimation animation;

        public BeltItem(long id, ItemStack stack) { this(0, id, stack); }

        public BeltItem(float progress, long id, ItemStack stack) {
            this.id = id;
            this.stack = stack;
            this.progress = this.previousProgress = progress;
            this.animation = new ProgressAnimation(progress);
        }

        @Override public float progress() { return progress; }
        @Override public int count() { return FluidPackets.isPacket(stack) ? FluidPackets.amount(stack) : stack.getCount(); }
        @Override public void progress(float value) { previousProgress = progress; progress = value; }
        public float renderedProgress(double tick) { return (float) animation.value(tick); }
        public boolean visible(double tick) { return tick >= bornTick && tick < retiredTick; }

        public CompoundTag write(HolderLookup.Provider lookup, String progressKey, String stackKey) {
            var tag = new CompoundTag();
            tag.putFloat(progressKey, progress);
            tag.putFloat("previousProgress", previousProgress);
            tag.putLong("id", id);
            TransportStacks.write(tag, stackKey, stack, lookup);
            return tag;
        }

        public static void readItems(Deque<BeltItem> items, ListTag list,
                                     HolderLookup.Provider lookup, Level world,
                                     String progressKey, String stackKey, long snapshotTick,
                                     BeltVisualState visualState) {
            boolean client = world != null && world.isClientSide;
            double renderedTick = client ? visualState.presentationTick(BeltRenderClock.now(world)) : snapshotTick;
            applySnapshot(items, list, lookup, progressKey, stackKey, snapshotTick, client, renderedTick);
        }

        /** Shared snapshot merge, independent of a live world so endpoint transitions can be tested. */
        public static void applySnapshot(Deque<BeltItem> items, ListTag list,
                                          HolderLookup.Provider lookup,
                                          String progressKey, String stackKey, long snapshotTick,
                                          boolean client, double renderedTick) {
            Map<Long, BeltItem> previous = new HashMap<>();
            if (client)
                for (var item : items) previous.put(item.id, item);
            items.clear();
            for (var entry : list) {
                var tag = (CompoundTag) entry;
                var stack = TransportStacks.read(tag, stackKey, lookup);
                if (stack.isEmpty()) continue;
                long id = tag.getLong("id");
                float progress = Math.clamp(tag.getFloat(progressKey), 0, 1);
                float previousProgress = tag.contains("previousProgress")
                        ? Math.clamp(tag.getFloat("previousProgress"), 0, progress) : progress;
                var item = previous.remove(id);
                if (item == null || !FluidPackets.sameContents(item.stack, stack)) {
                    item = new BeltItem(progress, id, stack);
                    item.animation.reset(previousProgress, snapshotTick - 1);
                    item.bornTick = previousProgress == 0 ? snapshotTick : Double.NEGATIVE_INFINITY;
                } else {
                    item.animation.update(previousProgress, snapshotTick - 1);
                }
                if (FluidPackets.isPacket(stack)) FluidPackets.set(item.stack, FluidPackets.get(stack));
                item.stack.setCount(stack.getCount()); // Partial insertion/pickup must not reset interpolation.
                item.progress = progress;
                item.previousProgress = previousProgress;
                item.animation.update(progress, snapshotTick);
                items.addLast(item);
            }
            // Delay removal by the same presentation buffer so packets visibly reach the endpoint.
            if (client) {
                for (var item : previous.values()) {
                    if (item.retiredTick == Double.POSITIVE_INFINITY) {
                        item.animation.finish(snapshotTick);
                        item.retiredTick = snapshotTick;
                    }
                    if (item.retiredTick > renderedTick) items.addLast(item);
                }
            }
        }
    }

    public static final class BeltData {
        private final List<Tuple<Vec3, Vec3>> allPoints;
        private final SplineUtil.ArcLengthPath arcPath;

        public BeltData(List<Tuple<Vec3, Vec3>> points, double[] lengths) {
            this(points, SplineUtil.ArcLengthPath.create(points, lengths));
        }

        BeltData(List<Tuple<Vec3, Vec3>> points, SplineUtil.ArcLengthPath arcPath) {
            this.allPoints = List.copyOf(points);
            this.arcPath = arcPath;
        }

        public List<Tuple<Vec3, Vec3>> allPoints() { return allPoints; }
        public double totalLength() { return arcPath.length(); }
        public boolean isVertical() {
            return allPoints.size() == 2 && Math.abs(allPoints.get(0).getB().y) > .999
                    && Math.abs(allPoints.get(1).getB().y) > .999;
        }
        private pureneko.conveyor_belt_plus.util.BeltHitPath interactionPath;
        public pureneko.conveyor_belt_plus.util.BeltHitPath interactionPath() {
            if (interactionPath == null) interactionPath = new pureneko.conveyor_belt_plus.util.BeltHitPath(this);
            return interactionPath;
        }
        public SplineUtil.ArcLengthPath arcPath() { return arcPath; }

        public static @Nullable BeltData create(ChuteBlockEntity entity) {
            if (entity.getLevel() == null || entity.target == null)
                return null;

            if (entity.mounts.shape() != null) return entity.mounts.shape().path();
            var targetNode = ConveyorNodeUtil.get(entity.getLevel(), entity.getTarget());
            if (targetNode == null) return null;
            return create(entity.getLevel(), entity.getBlockPos(), entity.getOwnFacing(), entity.getTarget(),
                    entity.targetFacing, entity.getMidPointsWithTangents(), true, 0, 0);
        }

        public static @Nullable BeltData create(Level world, BlockPos start, Direction startFacing,
                                                 BlockPos target, Direction targetFacing,
                                                 List<Tuple<BlockPos, Direction>> midPoints) {
            return create(world, start, startFacing, target, targetFacing, midPoints, true, 0);
        }

        public static Vec3 anchor(Level world, BlockPos pos, Direction port) {
            var stand = ConveyorNodeUtil.support(world, pos);
            if (world.getBlockEntity(pos) instanceof ConveyorSplitterBlockEntity
                    || stand != null && (stand.outgoingBeltTier(port) > 0 || stand.inputs().containsKey(port))
                    || world.getBlockState(pos).is(BlockContent.CONVEYOR_SUPPORT_BLOCK.get()))
                return pos.getCenter();
            // Rotate the horizontal interface connection plane with the model, including vertical endpoints.
            return pos.getCenter().subtract(Vec3.atLowerCornerOf(port.getNormal()).scale(.5));
        }

        public static @Nullable BeltData create(Level world, BlockPos start, Direction startFacing,
                                                 BlockPos target, Direction targetFacing,
                                                 List<Tuple<BlockPos, Direction>> midPoints, boolean validate) {
            return create(world, start, startFacing, target, targetFacing, midPoints, validate, 0);
        }

        public static @Nullable BeltData create(Level world, BlockPos start, Direction startFacing,
                                                 BlockPos target, Direction targetFacing,
                                                 List<Tuple<BlockPos, Direction>> midPoints, boolean validate,
                                                 double minimumAngleDegrees) {
            return create(world, start, startFacing, target, targetFacing, midPoints, validate,
                    SplineUtil.DEFAULT_MIN_TURN_RADIUS, minimumAngleDegrees);
        }

        public static @Nullable BeltData create(Level world, BlockPos start, Direction startFacing,
                                                BlockPos target, Direction targetFacing,
                                                List<Tuple<BlockPos, Direction>> midPoints, boolean validate,
                                                double minimumTurnRadius, double minimumAngleDegrees) {
            return createAt(start, startFacing, target, targetFacing, midPoints, validate,
                    minimumTurnRadius, minimumAngleDegrees, anchor(world, start, startFacing),
                    anchor(world, target, targetFacing));
        }

        public static @Nullable BeltData createAt(BlockPos start, Direction startFacing,
                                                   BlockPos target, Direction targetFacing,
                                                   List<Tuple<BlockPos, Direction>> midPoints, boolean validate,
                                                   double minimumTurnRadius, double minimumAngleDegrees,
                                                   Vec3 conveyorStartPointVisual, Vec3 conveyorEndPointVisual) {
            return createAt(start, startFacing, target, targetFacing, midPoints, validate, minimumTurnRadius,
                    minimumAngleDegrees, new Tuple<>(conveyorStartPointVisual, Vec3.atLowerCornerOf(startFacing.getNormal())),
                    new Tuple<>(conveyorEndPointVisual, Vec3.atLowerCornerOf(targetFacing.getOpposite().getNormal())));
        }

        /** Port directions identify connections. At a cut, the actual curve can meet a port at an angle. */
        public static @Nullable BeltData createAt(BlockPos start, Direction startFacing,
                                                   BlockPos target, Direction targetFacing,
                                                   List<Tuple<BlockPos, Direction>> midPoints, boolean validate,
                                                   double minimumTurnRadius, double minimumAngleDegrees,
                                                   Tuple<Vec3, Vec3> from, Tuple<Vec3, Vec3> to) {
            // Vertical endpoints form one straight lift. Turns use separate interfaces on a shared container.
            if (startFacing.getAxis().isVertical() || targetFacing.getAxis().isVertical()) {
                int rise = Integer.compare(target.getY(), start.getY());
                if (start.getX() != target.getX() || start.getZ() != target.getZ() || rise == 0
                        || !midPoints.isEmpty() || startFacing != (rise > 0 ? Direction.UP : Direction.DOWN)
                        || targetFacing != startFacing.getOpposite()) return null;
            }
            var transformedMidPoints = midPoints.stream()
                    .map(elem -> new Tuple<>(elem.getA().getCenter(),
                            Vec3.atLowerCornerOf(elem.getB().getNormal())))
                    .toList();
            var segmentPoints = SplineUtil.getPointPairs(from.getA(), from.getB(), to.getA(), to.getB(), transformedMidPoints);
            var arcPath = SplineUtil.ArcLengthPath.create(segmentPoints);
            if (validate && !SplineUtil.isPathUsable(arcPath, from.getB(), to.getB(),
                    minimumTurnRadius, minimumAngleDegrees))
                return null;
            return new BeltData(segmentPoints, arcPath);
        }

    }
}
