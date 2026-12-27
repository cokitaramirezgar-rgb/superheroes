package com.superheroes;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: se presiono o se solto la tecla de la rafaga. */
public record BeamPayload(boolean firing) implements CustomPacketPayload {
    public static final Type<BeamPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, "beam"));

    public static final StreamCodec<ByteBuf, BeamPayload> CODEC =
            ByteBufCodecs.BOOL.map(BeamPayload::new, BeamPayload::firing);

    @Override
    public Type<BeamPayload> type() {
        return TYPE;
    }
}
