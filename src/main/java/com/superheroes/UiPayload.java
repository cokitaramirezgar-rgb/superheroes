package com.superheroes;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: "menu" (niveles) o "game" (letras). */
public record UiPayload(String action, String data) implements CustomPacketPayload {
    public static final Type<UiPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, "ui"));

    public static final StreamCodec<ByteBuf, UiPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, UiPayload::action,
            ByteBufCodecs.STRING_UTF8, UiPayload::data,
            UiPayload::new);

    @Override
    public Type<UiPayload> type() {
        return TYPE;
    }
}
