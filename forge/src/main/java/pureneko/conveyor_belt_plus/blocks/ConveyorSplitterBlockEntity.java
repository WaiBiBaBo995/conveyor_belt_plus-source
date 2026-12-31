package pureneko.conveyor_belt_plus.blocks;

import org.jetbrains.annotations.Nullable;
import pureneko.conveyor_belt_plus.registry.BlockContent;
import pureneko.conveyor_belt_plus.registry.BlockEntitiesContent;
import pureneko.conveyor_belt_plus.util.BeltQuad;
import pureneko.conveyor_belt_plus.util.BeltTiers;
import pureneko.conveyor_belt_plus.util.BeltLayout;
import pureneko.conveyor_belt_plus.util.BeltTransport;
import pureneko.conveyor_belt_plus.util.TransportStacks;
import pureneko.conveyor_belt_plus.util.SplitDistribution;
import pureneko.conveyor_belt_plus.filter.FilterRule;
import pureneko.conveyor_belt_plus.util.FluidPackets;
import pureneko.conveyor_belt_plus.util.ItemRate;
import pureneko.conveyor_belt_plus.util.BeltVisualState;
import pureneko.conveyor_belt_plus.util.BeltRenderClock;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A four-sided logistics device with one cached item type.
 * Each side becomes an input or output according to how the belt is connected.
 */
public class ConveyorSplitterBlockEntity extends BlockEntity
        implements BlockEntityTicker<ConveyorSplitterBlockEntity>, ConveyorNode {

    private long nextItemId;

    private ItemStack cachedItem = ItemStack.EMPTY;
    private final Deque<Integer> cachedBatches = new ArrayDeque<>();
    private final Map<Direction, BlockPos> incomingSources = new EnumMap<>(Direction.class);
    private final Map<Direction, Route> outgoing = new EnumMap<>(Direction.class);
    private final Map<Direction, SplitterValve> valves = new EnumMap<>(Direction.class);
    private int roundRobinIndex;

    public SplitterValve valve(Direction face) {
        return valves.computeIfAbsent(face, ignored -> new SplitterValve());
    }

    public boolean configure(Direction face, boolean enabled, int input, int output, boolean whitelist) {
        if (!face.getAxis().isHorizontal() || input < -1 || output < -1 || input > ItemRate.MAX
                || output > ItemRate.MAX || level == null || level.isClientSide || this instanceof ConveyorSupportBlockEntity)
            return false;
        valve(face).configure(enabled, input, output, whitelist);
        changedRoute();
        return true;
    }

    public boolean setRule(Direction face, int index, FilterRule rule) {
        if (!face.getAxis().isHorizontal() || level == null || level.isClientSide
                || this instanceof ConveyorSupportBlockEntity || !valve(face).setRule(index, rule)) return false;
        changedRoute();
        return true;
    }

    private boolean rateLimited(List<Route> ready) {
        for (var dir : incomingSources.keySet()) {
            var valve = valves.get(dir);
            if (valve != null && valve.enabled() && valve.inputRate() > 0) return true;
        }
        for (var route : ready) if (valve(route.port).outputRate() > 0) return true;
        return false;
    }
    private boolean networkDirty;
    private int checkConnectionsIn = 40;

    public ConveyorSplitterBlockEntity(BlockPos pos, BlockState state) {
        this(BlockEntitiesContent.SPLITTER.get(), pos, state);
    }

    protected ConveyorSplitterBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type,
                                          BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override public BeltLink link(Direction port) {
        var route = outgoing.get(port);
        return route == null ? null : new BeltLink(new BeltLink.Key(worldPosition, port),
                route.target, route.targetPort, route.beltTier, route.mounts);
    }

    @Override public Map<Direction, BlockPos> inputs() { return Map.copyOf(incomingSources); }

    @Override public void setBeltPaint(Direction port, BeltPaint paint) {
        var route = outgoing.get(port);
        if (route == null || paint.equals(route.mounts.paint())) return;
        route.mounts = route.mounts.withPaint(paint);
        route.renderedModel = null;
        changedRoute();
    }

    @Override public void installMounts(Direction port, BeltMounts receipt) {
        var route = outgoing.get(port);
        if (route == null) return;
        route.mounts = receipt;
        link(port).index(level, true);
        changedRoute();
    }

    private void changedRoute() {
        networkDirty = true;
        setChanged();
        if (level instanceof ServerLevel server) server.getChunkSource().blockChanged(worldPosition);
    }

    @Override public void detach(Direction port, java.util.function.Consumer<ItemStack> refund) {
        var link = link(port);
        if (link == null || level == null || level.isClientSide) return;
        var removed = outgoing.remove(port);
        link.release(level, removed.movingItems, refund);
        changedRoute();
    }

    @Override public void disconnectInput(Direction port, BlockPos source) {
        if (incomingSources.remove(port, source)) changedRoute();
    }

    /** The same output and its cargo have moved to the colocated interface. */
    void forgetTransferredOutput(Direction port) {
        outgoing.remove(port);
        changedRoute();
    }

    protected boolean hasIncoming() { return !incomingSources.isEmpty(); }
    protected boolean hasOutgoing() { return !outgoing.isEmpty(); }
    protected boolean hasInputOn(Direction port) { return incomingSources.containsKey(port); }

    /** A support hands a whole packet to its continuation without storing it in a splitter buffer. */
    protected boolean forward(ItemStack stack, Direction inlet) {
        if (level == null || level.isClientSide || stack.isEmpty() || !incomingSources.containsKey(inlet)
                || outgoing.size() != 1) return false;
        var route = outgoing.values().iterator().next();
        if (route.beltData == null || !level.hasChunkAt(route.target)
                || !BeltTransport.canLoad(route.movingItems, route.beltData.totalLength())) return false;
        route.movingItems.addFirst(new ChuteBlockEntity.BeltItem(nextItemId++, stack.copy()));
        changedRoute();
        return true;
    }

    public int getCachedItemCount() {
        return cachedItem.isEmpty() ? 0 : cachedItem.getCount();
    }

    /** A display snapshot, never a mutable reference to the transport buffer. */
    public ItemStack getCachedItemSnapshot() { return cachedItem.copy(); }

    public Iterable<Route> getRoutes() {
        return outgoing.values();
    }

    @Override public boolean insertOnBelt(Direction port, float progress, ItemStack stack) {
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
        var route = outgoing.get(port);
        return route == null ? null : new BeltPickup.Access(route.beltData, route.beltTier, route.movingItems);
    }

    @Override
    public void tick(Level world, BlockPos pos, BlockState state, ConveyorSplitterBlockEntity blockEntity) {
        if (!world.isClientSide && --checkConnectionsIn == 0) {
            checkConnectionsIn = 40;
            checkLoadedConnections(world);
        }
        for (var route : outgoing.values()) {
            if (!world.hasChunkAt(route.target)) continue;
            if (!world.isClientSide && route.mounts == BeltMounts.LEGACY && !route.supports.isEmpty()
                    && route.supports.stream().allMatch(p -> world.hasChunkAt(p)
                            && ConveyorNodeUtil.support(world, p) != null)) {
                installMounts(route.port, BeltMounts.capture(world, 1, route.supports, route.supports));
            }
            if (route.beltData == null)
                route.beltData = createBeltData(route);
        }

        if (world.isClientSide) return;

        for (var route : outgoing.values()) {
            if (route.beltData != null && world.hasChunkAt(route.target))
                moveItemsOnRoute(world, route);
        }
        dispatchCachedItems();

        if (networkDirty && world instanceof ServerLevel serverWorld) {
            serverWorld.getChunkSource().blockChanged(pos);
            networkDirty = false;
        }
    }

    /** One endpoint may have been mined while its partner was unloaded.
     * Only check loaded endpoints. Intermediate stands are construction aids. */
    private void checkLoadedConnections(Level world) {
        if (incomingSources.entrySet().removeIf(input -> world.hasChunkAt(input.getValue())
                && BeltLink.input(world, input.getValue(), worldPosition, input.getKey()) == null)) changedRoute();
        for (var port : List.copyOf(outgoing.keySet())) {
            var route = outgoing.get(port);
            if (!world.hasChunkAt(route.target)) continue;
            var target = ConveyorNodeUtil.inlet(world, route.target, route.targetPort);
            if (target == null || !target.hasInputPort(route.targetPort))
                detach(port, stack -> drop(world, worldPosition, stack));
            else if (route.checkJoin && this instanceof ConveyorSupportBlockEntity start
                    && target instanceof ConveyorSupportBlockEntity end)
                repairSavedJoin(world, route, start, end);
        }
    }

    /** Older repairs between two cuts were saved as centre-to-centre curves.
     * Only replace that bridge, never the sliced neighbours or their cargo. */
    private void repairSavedJoin(Level world, Route route, ConveyorSupportBlockEntity start,
                                 ConveyorSupportBlockEntity end) {
        if (hasIncoming() && !world.hasChunkAt(incomingSources.values().iterator().next())) return;
        route.checkJoin = false;
        var shape = route.mounts.shape();
        if (shape == null || shape.from() != 0 || shape.to() != 1 || shape.controls().size() != 4
                || !shape.controls().get(0).equals(worldPosition.getCenter())
                || !shape.controls().get(2).equals(route.target.getCenter())
                || !worldPosition.equals(end.inputs().get(route.targetPort))
                || start.incomingCut() == null && end.outgoingCut() == null) return;
        var plan = BeltLayout.plan(world, worldPosition, route.port, route.target, route.targetPort,
                List.of(), null, null, null, true, true);
        if (plan == null || plan.blocked() != null) return;
        var aligned = route.mounts.withShape(plan.path());
        if (shape.equals(aligned.shape())) return;
        route.mounts = aligned;
        route.beltData = plan.path();
        route.renderedModel = null;
        changedRoute();
    }

    private void moveItemsOnRoute(Level world, Route route) {
        var step = BeltTransport.tickWithMotion(route.movingItems, route.beltData.totalLength(), BeltTiers.speed(route.beltTier),
                packet -> ConveyorNodeUtil.accept(world, route.target, route.targetPort, packet.stack));
        route.visualState.advance(step.distanceMoved(), world.getGameTime());
        if (step.changed()) {
            networkDirty = true;
            setChanged();
        }
    }

    private void dispatchCachedItems() {
        boolean changed = false;
        while (!cachedItem.isEmpty() && !cachedBatches.isEmpty()) {
            var routes = getReadyRoutes();
            if (routes == null) break;

            if (pureneko.conveyor_belt_plus.util.FluidPackets.isPacket(cachedItem)) {
                var fluid = pureneko.conveyor_belt_plus.util.FluidPackets.get(cachedItem);
                var distribution = SplitDistribution.divide(fluid.getAmount(), routes.size(), roundRobinIndex);
                for (int i = 0; i < routes.size(); i++) {
                    int amount = distribution.counts()[i];
                    if (amount > 0) routes.get(i).movingItems.addFirst(new ChuteBlockEntity.BeltItem(nextItemId++,
                            pureneko.conveyor_belt_plus.util.FluidPackets.create(pureneko.conveyor_belt_plus.util.FluidPackets.withAmount(fluid, amount))));
                }
                cachedItem = ItemStack.EMPTY;
                cachedBatches.clear();
                roundRobinIndex = distribution.nextIndex();
                networkDirty = changed = true;
                break;
            }
            // Combine paced arrivals into one packet when physical spacing holds them up.
            // Preserve original batch boundaries on unthrottled networks.
            int batchSize = Math.min(cachedItem.getCount(), cachedBatches.peekFirst());
            if (rateLimited(routes)) batchSize = Math.min(cachedItem.getCount(), Math.max(batchSize, cachedItem.getMaxStackSize()));
            // Only take a slow port's share up front if the rest of this batch
            // could leave on an unrestricted port. Closed or filtered exits do
            // not cause the remaining port to dump an entire second at once.
            boolean splitBatch = routes.size() > 1
                    && routes.stream().anyMatch(route -> valve(route.port).outputRate() == ItemRate.UNLIMITED);
            var capacities = new int[routes.size()];
            for (int i = 0; i < routes.size(); i++)
                capacities[i] = valve(routes.get(i).port).output.available(level.getGameTime(), splitBatch);
            var distribution = SplitDistribution.capped(batchSize, capacities, roundRobinIndex);
            int sent = 0;
            for (int i = 0; i < routes.size(); i++) {
                int count = distribution.counts()[i];
                if (count == 0) continue;
                var route = routes.get(i);
                route.movingItems.addFirst(new ChuteBlockEntity.BeltItem(nextItemId++, cachedItem.copyWithCount(count)));
                valve(route.port).output.consume(count);
                sent += count;
            }
            if (sent == 0) break;
            networkDirty = true;
            cachedItem.shrink(sent);
            while (sent > 0) {
                int batch = cachedBatches.removeFirst();
                if (batch > sent) cachedBatches.addFirst(batch - sent);
                sent -= Math.min(sent, batch);
            }
            if (cachedItem.isEmpty()) cachedItem = ItemStack.EMPTY;
            roundRobinIndex = distribution.nextIndex();
            changed = true;
        }

        if (cachedItem.isEmpty()) cachedBatches.clear();
        if (changed) setChanged();
    }

    /** Each input batch is split only across outputs whose entrance currently has room. */
    private @Nullable List<Route> getReadyRoutes() {
        if (outgoing.isEmpty()) return null;
        List<Route> ready = null;
        for (var route : outgoing.values()) {
            if (route.beltData == null || !level.hasChunkAt(route.target)) continue;
            boolean space = BeltTransport.canLoad(route.movingItems, route.beltData.totalLength());
            if (!FluidPackets.isPacket(cachedItem)) {
                var valve = valve(route.port);
                if (!valve.allows(cachedItem) || valve.outputRate() == 0) continue;
                if (!space) valve.output.available(level.getGameTime(), false); // accumulate while waiting for spacing
            }
            if (!space) continue;
            if (ready == null) ready = new ArrayList<>(outgoing.size());
            ready.add(route);
        }
        return ready;
    }

    @Override
    public boolean hasInputPort(Direction port) {
        return port.getAxis().isHorizontal();
    }

    @Override
    public boolean hasOutputPort(Direction port) {
        return port.getAxis().isHorizontal();
    }

    @Override
    public boolean isPortUsed(Direction port) {
        return incomingSources.containsKey(port) || outgoing.containsKey(port);
    }

    @Override public int outgoingBeltTier(Direction port) {
        var route = outgoing.get(port);
        return route == null ? 0 : route.beltTier;
    }

    @Override public boolean upgradeOutgoingBelt(Direction port, int tier) {
        if (level == null || level.isClientSide || !pureneko.conveyor_belt_plus.util.TierUpgrade.isUpgrade(outgoingBeltTier(port), tier)) return false;
        outgoing.get(port).beltTier = tier;
        networkDirty = true;
        setChanged();
        if (level instanceof ServerLevel serverWorld) serverWorld.getChunkSource().blockChanged(worldPosition);
        return true;
    }

    @Override
    public void connectIncoming(Direction port, BlockPos source) {
        if (hasInputPort(port) && !isPortUsed(port)) {
            incomingSources.put(port, source);
            networkDirty = true;
            setChanged();
        }
    }

    @Override public void retainCargo(Direction port, float progress, ItemStack stack) {
        outgoing.get(port).movingItems.addLast(new ChuteBlockEntity.BeltItem(progress, nextItemId++, stack));
    }

    @Override public boolean connectPlanned(Direction port, BlockPos target, Direction targetPort,
                                             List<BlockPos> supports, int tier, BeltMounts receipt) {
        if (!hasOutputPort(port) || isPortUsed(port) || receipt.shape() == null) return false;
        var route = new Route(port, target, targetPort, List.copyOf(supports), BeltTiers.normalize(tier));
        route.beltData = receipt.shape().path();
        outgoing.put(port, route);
        installMounts(port, receipt);
        return true;
    }

    @Override
    public boolean connectOutgoing(Direction port, BlockPos target, Direction targetPort,
                                   List<BlockPos> supports, int beltTier) {
        if (!hasOutputPort(port) || isPortUsed(port)) return false;
        var route = new Route(port, target, targetPort, List.copyOf(supports), BeltTiers.normalize(beltTier));
        route.beltData = createBeltData(route, ConveyorConfig.minimumBeltTurnRadius(), ConveyorConfig.minimumBeltAngle());
        if (route.beltData == null) return false;
        route.mounts = BeltMounts.capture(level, 1, supports, supports);
        outgoing.put(port, route);
        networkDirty = true;
        setChanged();
        if (level instanceof ServerLevel serverWorld)
            serverWorld.getChunkSource().blockChanged(worldPosition);
        return true;
    }

    @Override
    public boolean acceptFromBelt(ItemStack stack, Direction port) {
        if (level == null || level.isClientSide || !hasInputPort(port) || !incomingSources.containsKey(port)
                || stack.isEmpty()) return false;
        // A fluid batch is one carrier with an independent mB quantity; never stack carriers together.
        if (pureneko.conveyor_belt_plus.util.FluidPackets.isPacket(stack)
                && (!cachedItem.isEmpty() || stack.getCount() != 1 || pureneko.conveyor_belt_plus.util.FluidPackets.amount(stack) <= 0)) return false;
        if (!cachedItem.isEmpty() && !ItemStack.isSameItemSameTags(cachedItem, stack)) return false;

        var freeSpace = ConveyorConfig.splitterBufferItems() - getCachedItemCount();
        if (stack.getCount() > freeSpace) return false;
        if (!FluidPackets.isPacket(stack)) {
            var valve = valve(port);
            if (!valve.allows(stack) || stack.getCount() > valve.input.available(level.getGameTime(), false)) return false;
            valve.input.consume(stack.getCount());
        }

        if (cachedItem.isEmpty())
            cachedItem = stack.copy();
        else
            cachedItem.grow(stack.getCount());
        cachedBatches.addLast(stack.getCount());
        setChanged();
        networkDirty = true;
        return true;
    }

    /** Oversized batches wait on the incoming belt and fill the buffer in bounded pieces. */
    public boolean acceptPartialFromBelt(ItemStack stack, Direction port) {
        if (level == null || level.isClientSide || !incomingSources.containsKey(port) || stack.isEmpty()) return false;
        int count = Math.min(stack.getCount(), ConveyorConfig.splitterBufferItems() - getCachedItemCount());
        if (!FluidPackets.isPacket(stack)) {
            var valve = valve(port);
            if (!valve.allows(stack)) return false;
            count = Math.min(count, valve.input.available(level.getGameTime(), false));
        }
        if (count <= 0 || !acceptFromBelt(stack.copyWithCount(count), port)) return false;
        stack.shrink(count);
        return stack.isEmpty();
    }

    @Override
    public void markTargeted(BlockPos source) {
        // The source belt owns the connection. The stored source positions are used for persistence.
    }

    @Override
    public void disconnectOutgoingTo(BlockPos destination) {
        for (var port : List.copyOf(outgoing.keySet())) {
            if (outgoing.get(port).target.equals(destination))
                detach(port, stack -> drop(level, worldPosition, stack));
        }
    }

    @Override
    public void disconnectIncomingFrom(BlockPos source) {
        var removed = incomingSources.entrySet().removeIf(entry -> entry.getValue().equals(source));
        if (removed) {
            networkDirty = true;
            setChanged();
        }
    }

    private @Nullable ChuteBlockEntity.BeltData createBeltData(Route route) {
        return createBeltData(route, 0, 0);
    }

    private @Nullable ChuteBlockEntity.BeltData createBeltData(Route route, double minimumTurnRadius,
                                                             double minimumAngleDegrees) {
        if (level == null || ConveyorNodeUtil.get(level, route.target) == null) return null;
        if (route.mounts.shape() != null) return route.mounts.shape().path();
        var midpoints = route.mounts.guides(level, route.supports);
        return ChuteBlockEntity.BeltData.create(level, worldPosition, route.port, route.target,
                route.targetPort, midpoints, true, minimumTurnRadius, minimumAngleDegrees);
    }

    public void dropContent(Level world, BlockPos pos) {
        for (var input : inputs().entrySet())
            ConveyorNodeUtil.disconnectSource(world, input.getValue(), pos, input.getKey());
        if (!cachedItem.isEmpty()) drop(world, pos, cachedItem);
        cachedItem = ItemStack.EMPTY;
        cachedBatches.clear();
        for (var port : List.copyOf(outgoing.keySet())) detach(port, stack -> drop(world, pos, stack));
        incomingSources.clear();
    }

    private static void drop(Level world, BlockPos pos, ItemStack stack) {
        TransportStacks.drop(world, pos, stack);
    }

    @Override
    protected void saveAdditional(CompoundTag nbt) {
        super.saveAdditional(nbt);
        var registryLookup = level == null ? net.minecraft.core.RegistryAccess.EMPTY : level.registryAccess();
        TransportStacks.write(nbt, "cache", cachedItem, registryLookup);
        nbt.putLong("nextItemId", nextItemId);
        nbt.putLong("snapshotTick", level == null ? 0 : level.getGameTime());
        nbt.putIntArray("cacheBatches", cachedBatches.stream().mapToInt(Integer::intValue).toArray());

        var inputs = new ListTag();
        incomingSources.forEach((port, source) -> {
            var entry = new CompoundTag();
            entry.putByte("port", (byte) port.get3DDataValue());
            entry.putLong("source", source.asLong());
            inputs.add(entry);
        });
        nbt.put("incoming", inputs);

        var routes = new ListTag();
        outgoing.forEach((port, route) -> {
            var entry = new CompoundTag();
            entry.putByte("port", (byte) port.get3DDataValue());
            entry.putLong("target", route.target.asLong());
            entry.putByte("targetPort", (byte) route.targetPort.get3DDataValue());
            entry.putInt("beltTier", route.beltTier);
            if (route.mounts != BeltMounts.LEGACY) route.mounts.write(entry);
            entry.putDouble("beltDistance", route.visualState.distance());
            entry.putDouble("beltStep", level == null ? 0 : route.visualState.snapshotStep(level.getGameTime()));

            var supports = new ListTag();
            for (var support : route.supports) {
                var supportTag = new CompoundTag();
                supportTag.putLong("pos", support.asLong());
                supports.add(supportTag);
            }
            entry.put("supports", supports);

            var moving = new ListTag();
            for (var item : route.movingItems)
                moving.add(item.write(registryLookup, "progress", "stack"));
            entry.put("moving", moving);
            routes.add(entry);
        });
        nbt.put("outgoing", routes);
        nbt.putInt("roundRobin", roundRobinIndex);
        var settings = new CompoundTag();
        valves.forEach((face, valve) -> {
            if (!valve.isDefault()) settings.put(face.getName(), valve.save(registryLookup));
        });
        if (!settings.isEmpty()) nbt.put("valves", settings);
    }

    @Override
    public void load(CompoundTag nbt) {
        super.load(nbt);
        var registryLookup = level == null ? net.minecraft.core.RegistryAccess.EMPTY : level.registryAccess();
        var settings = nbt.getCompound("valves");
        valves.clear();
        for (var face : Direction.Plane.HORIZONTAL)
            if (settings.contains(face.getName())) valve(face).load(settings.getCompound(face.getName()), registryLookup);
        cachedItem = TransportStacks.read(nbt, "cache", registryLookup);
        nextItemId = nbt.getLong("nextItemId");
        cachedBatches.clear();
        var remainingCache = cachedItem.getCount();
        for (var batch : nbt.getIntArray("cacheBatches")) {
            if (batch <= 0 || remainingCache <= 0) continue;
            var accepted = Math.min(batch, remainingCache);
            cachedBatches.addLast(accepted);
            remainingCache -= accepted;
        }
        if (remainingCache > 0) cachedBatches.addLast(remainingCache);

        var previousRoutes = new EnumMap<>(outgoing);
        incomingSources.clear();
        outgoing.clear();

        for (var entry : nbt.getList("incoming", Tag.TAG_COMPOUND)) {
            var tag = (CompoundTag) entry;
            var port = Direction.from3DDataValue(tag.getByte("port"));
            if (port != null && hasInputPort(port))
                incomingSources.put(port, BlockPos.of(tag.getLong("source")));
        }

        for (var entry : nbt.getList("outgoing", Tag.TAG_COMPOUND)) {
            var tag = (CompoundTag) entry;
            var port = Direction.from3DDataValue(tag.getByte("port"));
            var targetPort = Direction.from3DDataValue(tag.getByte("targetPort"));
            if (port == null || targetPort == null || !hasOutputPort(port)) continue;

            var supports = new ArrayList<BlockPos>();
            for (var support : tag.getList("supports", Tag.TAG_COMPOUND))
                supports.add(BlockPos.of(((CompoundTag) support).getLong("pos")));

            var beltTier = tag.contains("beltTier", Tag.TAG_INT)
                    ? BeltTiers.normalize(tag.getInt("beltTier")) : BeltTiers.STANDARD;
            var target = BlockPos.of(tag.getLong("target"));
            var receipt = BeltMounts.read(tag);
            var route = previousRoutes.get(port);
            if (route == null || !route.target.equals(target) || route.targetPort != targetPort
                    || !route.supports.equals(supports) || !java.util.Objects.equals(route.mounts.shape(), receipt.shape()))
                route = new Route(port, target, targetPort, supports, beltTier);
            if (!route.mounts.paint().equals(receipt.paint())) route.renderedModel = null;
            route.mounts = receipt;
            route.beltTier = beltTier; // Keep client packet interpolation and animation during upgrades.
            long snapshotTick = nbt.getLong("snapshotTick");
            if (level != null && level.isClientSide)
                route.visualState.receive(tag.getDouble("beltDistance"), tag.getDouble("beltStep"),
                        snapshotTick, BeltRenderClock.now(level));
            else route.visualState.restore(tag.getDouble("beltDistance"));
            ChuteBlockEntity.BeltItem.readItems(route.movingItems,
                    tag.getList("moving", Tag.TAG_COMPOUND), registryLookup, level, "progress", "stack", snapshotTick, route.visualState);
            for (var item : route.movingItems) nextItemId = Math.max(nextItemId, item.id + 1);
            outgoing.put(port, route);
        }

        roundRobinIndex = Math.max(0, nbt.getInt("roundRobin"));
        if (level != null) {
            for (var route : outgoing.values())
                if (route.beltData == null) route.beltData = createBeltData(route);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        var tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return net.minecraftforge.common.extensions.IForgeBlockEntity.INFINITE_EXTENT_AABB;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public static final class Route {
        private final Direction port;
        private final BlockPos target;
        private final Direction targetPort;
        private final List<BlockPos> supports;
        private int beltTier;
        private BeltMounts mounts = BeltMounts.LEGACY;
        private boolean checkJoin = true;
        private final Deque<ChuteBlockEntity.BeltItem> movingItems = new ArrayDeque<>();
        private ChuteBlockEntity.BeltData beltData;
        public BeltQuad[] renderedModel;
        private final BeltVisualState visualState = new BeltVisualState();

        private Route(Direction port, BlockPos target, Direction targetPort,
                      List<BlockPos> supports, int beltTier) {
            this.port = port;
            this.target = target;
            this.targetPort = targetPort;
            this.supports = supports;
            this.beltTier = beltTier;
        }

        public BeltVisualState getVisualState() { return visualState; }
        public Direction getPort() { return port; }
        public BeltPaint getBeltPaint() { return mounts.paint(); }
        public int getBeltTier() { return beltTier; }
        public ChuteBlockEntity.BeltData getBeltData() { return beltData; }
        public Iterable<ChuteBlockEntity.BeltItem> getMovingItems() { return movingItems; }
    }
}
