package pureneko.conveyor_belt_plus.network;

import java.util.WeakHashMap;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import pureneko.conveyor_belt_plus.blocks.BeltDye;
import pureneko.conveyor_belt_plus.blocks.BeltLink;
import pureneko.conveyor_belt_plus.compat.rts.RtsActions;
import pureneko.conveyor_belt_plus.network.NetworkChannel.Codec;

/** The server resolves the material, color, ray hit and extent of each change. */
public final class BeltDyeNetworking {
    private BeltDyeNetworking() {}
    private static final WeakHashMap<Player, Integer> LAST = new WeakHashMap<>();

    public record Request(BeltLink.Key key, boolean whole) {
        public static final Codec<Request> CODEC = Codec.ofStatic((buf, request) -> {
            buf.writeBlockPos(request.key.owner());
            buf.writeEnum(request.key.port());
            buf.writeBoolean(request.whole);
        }, buf -> new Request(new BeltLink.Key(buf.readBlockPos(), buf.readEnum(Direction.class)), buf.readBoolean()));
    }

    /** The RTS selection is only a filter for real server-side stacks. */
    public record Remote(Request request, Vec3 origin, Vec3 direction, ItemStack selected, boolean storage) {
        public static final Codec<Remote> CODEC = Codec.ofStatic((buf, value) -> {
            Request.CODEC.encode(buf, value.request);
            buf.writeDouble(value.origin.x); buf.writeDouble(value.origin.y); buf.writeDouble(value.origin.z);
            buf.writeDouble(value.direction.x); buf.writeDouble(value.direction.y); buf.writeDouble(value.direction.z);
            buf.writeItem(value.selected);
            buf.writeBoolean(value.storage);
        }, buf -> new Remote(Request.CODEC.decode(buf),
                new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                buf.readItem(), buf.readBoolean()));
    }

    private static boolean firstRequest(Player player) {
        var last = LAST.put(player, player.tickCount);
        return last == null || last != player.tickCount;
    }

    public static void register() {
        NetworkChannel.server(Request.class, Request.CODEC, (message, context) -> {
            var player = context.player();
            if (firstRequest(player)) BeltDye.paint(player, message.key, message.whole);
        });
        NetworkChannel.server(Remote.class, Remote.CODEC, (message, context) -> {
            if (ModList.get().isLoaded("rtsbuilding") && context.player() instanceof ServerPlayer player && firstRequest(player))
                RtsActions.paint(player, message.request.key, message.request.whole, message.origin,
                        message.direction, message.selected, message.storage);
        });
    }
}
