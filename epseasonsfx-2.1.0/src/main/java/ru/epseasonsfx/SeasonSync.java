package ru.epseasonsfx;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SeasonSync(int season) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SeasonSync> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("epseasonsfx", "season"));
    public static final StreamCodec<ByteBuf, SeasonSync> CODEC = ByteBufCodecs.VAR_INT.map(SeasonSync::new, SeasonSync::season);
    public static volatile int client = -1;

    @Override
    public CustomPacketPayload.Type<SeasonSync> type() {
        return TYPE;
    }
}
