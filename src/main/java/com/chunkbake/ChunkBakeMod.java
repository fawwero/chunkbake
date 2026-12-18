package com.chunkbake;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ChunkBakeMod implements ModInitializer {
    public static final String MOD_ID = "chunkbake";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final int TARGET_TOTAL_CHUNKS = 1024;
    private static final int CHUNKS_PER_TICK_LIMIT = 4;
    private static final long TICK_TIME_BUDGET_NANOS = 25_000_000L; // 25 ms per tick

    private static final Map<UUID, BakeJob> ACTIVE_JOBS = new HashMap<>();

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(
                ChunkBakePackets.TogglePayload.TYPE,
                ChunkBakePackets.TogglePayload.CODEC
        );
        PayloadTypeRegistry.clientboundPlay().register(
                ChunkBakePackets.StatusPayload.TYPE,
                ChunkBakePackets.StatusPayload.CODEC
        );

        ServerPlayNetworking.registerGlobalReceiver(ChunkBakePackets.TogglePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();
            server.execute(() -> handleToggle(server, player, payload.start()));
        });

        ServerTickEvents.END_SERVER_TICK.register(this::onServerTick);
        LOGGER.info("ChunkBake 1.1.0 initialized (client + dedicated server support).");
    }

    private void handleToggle(MinecraftServer server, ServerPlayer player, boolean startRequested) {
        UUID id = player.getUUID();
        BakeJob existing = ACTIVE_JOBS.remove(id);

        if (existing != null) {
            existing.save(server);
            ServerPlayNetworking.send(player, existing.toPayload(false, false, true));
            LOGGER.info("ChunkBake job cancelled for {}: {}/{} chunks (new={})",
                    player.getScoreboardName(), existing.processed, existing.queue.size(), existing.newlyGenerated);
            return;
        }

        if (!startRequested) {
            return;
        }

        // Security on dedicated servers: only OPs may trigger server-side chunk pre-generation
        if (server.isDedicatedServer() && !server.getPlayerList().isOp(player.nameAndId())) {
            player.sendSystemMessage(Component.literal(
                    "§c[ChunkBake] На этом сервере запускать предпрогрузку чанков могут только операторы (OP)."
            ));
            ServerPlayNetworking.send(player, new ChunkBakePackets.StatusPayload(false, false, true, 0, 0, 0, 0, 0));
            return;
        }

        int cx = player.chunkPosition().x();
        int cz = player.chunkPosition().z();
        ResourceKey<Level> dimension = player.level().dimension();
        List<long[]> spiral = buildSpiral(cx, cz, TARGET_TOTAL_CHUNKS);

        BakeJob job = new BakeJob(id, dimension, spiral, System.currentTimeMillis());
        ACTIVE_JOBS.put(id, job);

        ServerPlayNetworking.send(player, job.toPayload(true, false, false));
        LOGGER.info("ChunkBake job started for {} at chunk ({}, {}) in {} ({} chunks)",
                player.getScoreboardName(), cx, cz, dimension.identifier(), spiral.size());
    }

    private void onServerTick(MinecraftServer server) {
        if (ACTIVE_JOBS.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<UUID, BakeJob>> it = ACTIVE_JOBS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, BakeJob> entry = it.next();
            BakeJob job = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(job.playerId);

            if (player == null) {
                job.save(server);
                it.remove();
                continue;
            }

            ServerLevel level = server.getLevel(job.dimension);
            if (level == null) {
                ServerPlayNetworking.send(player, job.toPayload(false, false, true));
                it.remove();
                continue;
            }

            ServerChunkCache chunkSource = level.getChunkSource();
            long deadline = System.nanoTime() + TICK_TIME_BUDGET_NANOS;
            int batch = 0;

            while (job.processed < job.queue.size() && batch < CHUNKS_PER_TICK_LIMIT) {
                long[] pos = job.queue.get(job.processed);
                int cx = (int) pos[0];
                int cz = (int) pos[1];

                if (chunkSource.getChunkNow(cx, cz) != null) {
                    job.skipped++;
                } else {
                    chunkSource.getChunk(cx, cz, ChunkStatus.FULL, true);
                    job.newlyGenerated++;
                }
                job.processed++;
                batch++;

                if (System.nanoTime() >= deadline) {
                    break;
                }
            }

            job.ticksSinceSync++;
            if (job.processed >= job.queue.size()) {
                chunkSource.save(false);
                ServerPlayNetworking.send(player, job.toPayload(false, true, false));
                LOGGER.info("ChunkBake job finished for {}: {}/{} chunks (new={}, skipped={})",
                        player.getScoreboardName(), job.processed, job.queue.size(), job.newlyGenerated, job.skipped);
                it.remove();
            } else if (job.ticksSinceSync >= 5) {
                job.ticksSinceSync = 0;
                ServerPlayNetworking.send(player, job.toPayload(true, false, false));
            }
        }
    }

    private static List<long[]> buildSpiral(int cx, int cz, int count) {
        List<long[]> list = new ArrayList<>(count);
        int x = 0, z = 0;
        int dx = 0, dz = -1;
        for (int i = 0; i < count; i++) {
            list.add(new long[]{cx + x, cz + z});
            if (x == z || (x < 0 && x == -z) || (x > 0 && x == 1 - z)) {
                int tmp = dx;
                dx = -dz;
                dz = tmp;
            }
            x += dx;
            z += dz;
        }
        return list;
    }

    private static final class BakeJob {
        final UUID playerId;
        final ResourceKey<Level> dimension;
        final List<long[]> queue;
        final long startTimeMs;
        int processed = 0;
        int newlyGenerated = 0;
        int skipped = 0;
        int ticksSinceSync = 0;

        BakeJob(UUID playerId, ResourceKey<Level> dimension, List<long[]> queue, long startTimeMs) {
            this.playerId = playerId;
            this.dimension = dimension;
            this.queue = queue;
            this.startTimeMs = startTimeMs;
        }

        void save(MinecraftServer server) {
            ServerLevel level = server.getLevel(dimension);
            if (level != null) {
                level.getChunkSource().save(false);
            }
        }

        ChunkBakePackets.StatusPayload toPayload(boolean active, boolean finished, boolean cancelled) {
            int elapsedSec = (int) Math.max(0L, (System.currentTimeMillis() - startTimeMs) / 1000L);
            return new ChunkBakePackets.StatusPayload(
                    active, finished, cancelled, processed, queue.size(), newlyGenerated, skipped, elapsedSec
            );
        }
    }
}
