package com.voxelizer.network;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.block.ToolShape;
import com.voxelizer.item.ToolMode;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server, from the tool menu: the shape and size for the item in the main hand. */
public record ToolModePayload(int shape, int size) implements CustomPacketPayload {
    public static final Type<ToolModePayload> TYPE = new Type<>(VoxelizerMod.id("tool_mode"));
    public static final StreamCodec<ByteBuf, ToolModePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ToolModePayload::shape,
            ByteBufCodecs.VAR_INT, ToolModePayload::size,
            ToolModePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ToolModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            var stack = player.getMainHandItem();
            if (!ToolMode.applies(stack)) return;
            ToolShape shape = ToolShape.byId(payload.shape());
            ToolMode.set(player, stack, shape, payload.size());
            player.displayClientMessage(Component.translatable("message.voxelizer.tool_mode",
                    Component.translatable(shape.key()), ToolMode.size(player, stack)), true);
        });
    }
}
