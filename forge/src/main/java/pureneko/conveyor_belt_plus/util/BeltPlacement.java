package pureneko.conveyor_belt_plus.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import pureneko.conveyor_belt_plus.compat.rts.RtsCompat;

/**
 * Keep a local slice of Forge's placement snapshots. Ordinary item use only
 * rolls back the held stack on a cancelled event; this operation owns several
 * inventory slots and two nodes. Ask protection handlers before attaching them.
 */
public final class BeltPlacement implements AutoCloseable {
    private final Level world;
    private final boolean outerCapture;
    private final List<BlockSnapshot> snapshots = new ArrayList<>();
    private boolean committed;

    public BeltPlacement(Level world) {
        this.world = world;
        this.outerCapture = world.captureBlockSnapshots;
    }

    public static boolean allowed(Player player, BlockPos pos, boolean placing) {
        var level = player.level();
        return level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos)
                && (!RtsCompat.active(player) || RtsCompat.canBuild(player, pos, placing));
    }

    public boolean place(Player player, Map<BlockPos, BlockState> blocks, Direction face) {
        if (blocks.isEmpty()) return true;
        int offset = world.capturedBlockSnapshots.size();
        world.captureBlockSnapshots = true;
        try {
            for (var entry : blocks.entrySet()) {
                var pos = entry.getKey();
                if (!BeltLayout.replaceable(world, pos) || !world.setBlockAndUpdate(pos, entry.getValue()))
                    return false;
            }
        } finally {
            var own = world.capturedBlockSnapshots.subList(offset, world.capturedBlockSnapshots.size());
            snapshots.addAll(own);
            own.clear();
            world.captureBlockSnapshots = false;
        }
        if (snapshots.isEmpty()) return false;
        return snapshots.size() > 1 ? !ForgeEventFactory.onMultiBlockPlace(player, snapshots, face)
                : !ForgeEventFactory.onBlockPlace(player, snapshots.get(0), face);
    }

    public void commit() {
        committed = true;
        for (var snapshot : snapshots) {
            var pos = snapshot.getPos();
            var state = world.getBlockState(pos);
            state.onPlace(world, pos, snapshot.getReplacedBlock(), false);
            world.markAndNotifyBlock(pos, world.getChunkAt(pos), snapshot.getReplacedBlock(), state, snapshot.getFlag(), 512);
        }
    }

    @Override public void close() {
        boolean restoring = world.restoringBlockSnapshots;
        try {
            if (!committed) {
                world.captureBlockSnapshots = false;
                world.restoringBlockSnapshots = true;
                for (int i = snapshots.size() - 1; i >= 0; i--) snapshots.get(i).restore(true, false);
            }
        } finally {
            world.restoringBlockSnapshots = restoring;
            world.captureBlockSnapshots = outerCapture;
        }
    }
}
