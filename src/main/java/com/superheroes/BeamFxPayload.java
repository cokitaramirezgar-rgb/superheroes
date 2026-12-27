package com.superheroes;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> clientes: dibujar el rayo de una entidad. */
public record BeamFxPayload(int entityId, int mode, float length) implements CustomPacketPayload {
    public static final Type<BeamFxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, "beam_fx"));

    public static final StreamCodec<ByteBuf, BeamFxPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BeamFxPayload::entityId,
            ByteBufCodecs.VAR_INT, BeamFxPayload::mode,
            ByteBufCodecs.FLOAT, BeamFxPayload::length,
            BeamFxPayload::new);

    @Override
    public Type<BeamFxPayload> type() {
        return TYPE;
    }
}
