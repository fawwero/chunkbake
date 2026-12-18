package com.chunkbake;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public final class ChunkBakePackets {
    private ChunkBakePackets() {}

    public record TogglePayload(boolean start) implements CustomPacketPayload {
        public static final Type<TogglePayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(ChunkBakeMod.MOD_ID, "toggle")
        );

        public static final StreamCodec<RegistryFriendlyByteBuf, TogglePayload> CODEC = StreamCodec.of(
                (buf, payload) -> buf.writeBoolean(payload.start()),
                buf -> new TogglePayload(buf.readBoolean())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record StatusPayload(
            boolean active,
            boolean finished,
            boolean cancelled,
            int done,
            int total,
            int newlyGenerated,
            int skipped,
            int elapsedSec
    ) implements CustomPacketPayload {
        public static final Type<StatusPayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(ChunkBakeMod.MOD_ID, "status")
        );

        public static final StreamCodec<RegistryFriendlyByteBuf, StatusPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.active());
                    buf.writeBoolean(p.finished());
                    buf.writeBoolean(p.cancelled());
                    buf.writeVarInt(p.done());
                    buf.writeVarInt(p.total());
                    buf.writeVarInt(p.newlyGenerated());
                    buf.writeVarInt(p.skipped());
                    buf.writeVarInt(p.elapsedSec());
                },
                buf -> new StatusPayload(
                        buf.readBoolean(),
                        buf.readBoolean(),
                        buf.readBoolean(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readVarInt()
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
