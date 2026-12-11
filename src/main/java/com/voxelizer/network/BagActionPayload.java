package com.voxelizer.network;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.item.BagContents;
import com.voxelizer.item.VoxelBagItem;
import com.voxelizer.item.VoxelItem;
import com.voxelizer.registry.ModDataComponents;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -> server, from the bag screen: select a material to build with, or take a stack of it
 * out. The material is named, not just its slot, so a bag that changed meanwhile can't mix them up.
 */
public record BagActionPayload(boolean offhand, BlockState material, boolean takeOut) implements CustomPacketPayload {
    public static final Type<BagActionPayload> TYPE = new Type<>(VoxelizerMod.id("bag_action"));
    public static final StreamCodec<ByteBuf, BagActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, BagActionPayload::offhand,
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), BagActionPayload::material,
            ByteBufCodecs.BOOL, BagActionPayload::takeOut,
            BagActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BagActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            var bag = player.getItemInHand(payload.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            if (!(bag.getItem() instanceof VoxelBagItem)) return;
            BagContents contents = VoxelBagItem.contents(bag);
            int index = contents.indexOf(payload.material());
            if (index < 0) return;
            if (payload.takeOut()) {
                int n = Math.min(64, contents.entries().get(index).count());
                bag.set(ModDataComponents.BAG_CONTENTS.get(), contents.remove(payload.material(), n));
                player.getInventory().placeItemBackInInventory(VoxelItem.of(payload.material(), n));
            } else {
                bag.set(ModDataComponents.BAG_CONTENTS.get(), contents.select(index));
                player.displayClientMessage(Component.translatable("message.voxelizer.bag_selected",
                        VoxelItem.of(payload.material(), 1).getHoverName(), contents.entries().get(index).count()), true);
            }
        });
    }
}
