package com.voxelizer.network;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.item.ChiselItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server: "I left-clicked this exact spot with the chisel". The server re-checks everything. */
public record CarvePayload(BlockHitResult hit) implements CustomPacketPayload {
    public static final Type<CarvePayload> TYPE = new Type<>(VoxelizerMod.id("carve"));
    public static final StreamCodec<FriendlyByteBuf, CarvePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeBlockHitResult(payload.hit()),
            buf -> new CarvePayload(buf.readBlockHitResult()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CarvePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            var stack = player.getMainHandItem();
            if (!(stack.getItem() instanceof ChiselItem)) return;
            // Reach check against the claimed hit, like vanilla does for block interactions.
            if (!player.canInteractWithBlock(payload.hit().getBlockPos(), 1.0)) return;
            ChiselItem.carve(player.level(), player, stack, InteractionHand.MAIN_HAND, payload.hit());
        });
    }
}
