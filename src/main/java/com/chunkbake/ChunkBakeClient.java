package com.chunkbake;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;

public class ChunkBakeClient implements ClientModInitializer {
    public static final String MOD_ID = ChunkBakeMod.MOD_ID;
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final int MAX_RENDER_DISTANCE = 128;

    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(MOD_ID, "main")
    );

    public static final KeyMapping TOGGLE_KEY = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.chunkbake.toggle", InputConstants.KEY_F8, CATEGORY)
    );

    private static ChunkBakeClient instance;

    private boolean rangeUnlocked = false;
    private boolean baking = false;
    private ChunkBakeScreen activeScreen = null;

    private int processedCount = 0;
    private int targetTotal = ChunkBakeMod.TARGET_TOTAL_CHUNKS;
    private int newlyGeneratedCount = 0;
    private int skippedCount = 0;
    private int elapsedSec = 0;

    private float savedPitch = 0.0F;
    private int savedRenderDistance = 12;

    public static ChunkBakeClient getInstance() {
        return instance;
    }

    public int getProcessedCount() { return processedCount; }
    public int getTargetTotal() { return targetTotal; }
    public int getNewlyGeneratedCount() { return newlyGeneratedCount; }
    public int getSkippedCount() { return skippedCount; }
    public int getElapsedSec() { return elapsedSec; }

    @Override
    public void onInitializeClient() {
        instance = this;
        ClientPlayNetworking.registerGlobalReceiver(ChunkBakePackets.StatusPayload.TYPE, (payload, context) ->
                context.client().execute(() -> handleStatus(context.client(), payload))
        );
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        LOGGER.info("ChunkBake client 1.1.0 initialized! Press F8 to pre-generate chunks (cap: {}).", MAX_RENDER_DISTANCE);
    }

    private void onClientTick(Minecraft client) {
        if (!rangeUnlocked && client.options != null) {
            unlockRenderDistanceCap(client.options, MAX_RENDER_DISTANCE);
            rangeUnlocked = true;
        }

        while (TOGGLE_KEY.consumeClick()) {
            if (baking) {
                requestStop();
            } else {
                requestStart(client);
            }
        }

        if (!baking) {
            return;
        }

        if (client.level == null || client.player == null) {
            releaseLocalLock(client);
            return;
        }

        client.player.setXRot(90.0F);
        KeyMapping.releaseAll();

        if (activeScreen == null) {
            activeScreen = new ChunkBakeScreen();
            client.setScreenAndShow(activeScreen);
        }
    }

    private void requestStart(Minecraft client) {
        if (client.level == null || client.player == null) {
            return;
        }
        if (!ClientPlayNetworking.canSend(ChunkBakePackets.TogglePayload.TYPE)) {
            client.player.sendOverlayMessage(Component.literal(
                    "§e[ChunkBake] На этом сервере не установлен ChunkBake. Поставьте этот же JAR в папку mods сервера."
            ));
            return;
        }
        ClientPlayNetworking.send(new ChunkBakePackets.TogglePayload(true));
    }

    public void requestStop() {
        Minecraft client = Minecraft.getInstance();
        if (ClientPlayNetworking.canSend(ChunkBakePackets.TogglePayload.TYPE)) {
            ClientPlayNetworking.send(new ChunkBakePackets.TogglePayload(false));
        }
        // Release local lock immediately so the player is never stuck waiting if the server lags
        if (baking) {
            releaseLocalLock(client);
            if (client.player != null) {
                client.player.sendOverlayMessage(Component.literal(
                        String.format("§e[ChunkBake] Остановлено! Прогружено: §f%d §7(новых: %d)",
                                processedCount, newlyGeneratedCount)
                ));
            }
        }
    }

    private void handleStatus(Minecraft client, ChunkBakePackets.StatusPayload payload) {
        processedCount = payload.done();
        targetTotal = payload.total() > 0 ? payload.total() : ChunkBakeMod.TARGET_TOTAL_CHUNKS;
        newlyGeneratedCount = payload.newlyGenerated();
        skippedCount = payload.skipped();
        elapsedSec = payload.elapsedSec();

        if (payload.active()) {
            if (!baking && client.player != null && client.options != null) {
                savedPitch = client.player.getXRot();
                savedRenderDistance = Math.min(client.options.renderDistance().get(), MAX_RENDER_DISTANCE);
                client.player.setXRot(90.0F);
                client.options.renderDistance().set(2);
                KeyMapping.releaseAll();
                baking = true;
                activeScreen = new ChunkBakeScreen();
                client.setScreenAndShow(activeScreen);
            }
        } else {
            boolean wasBaking = baking;
            releaseLocalLock(client);
            if (client.player != null && (wasBaking || payload.finished()) && payload.total() > 0) {
                String msg = payload.finished()
                        ? String.format("§a[ChunkBake] Готово! Прогружено чанков: §f%d §7(новых: %d)", processedCount, newlyGeneratedCount)
                        : String.format("§e[ChunkBake] Остановлено! Сохранено прогруженных чанков: §f%d §7(новых: %d)", processedCount, newlyGeneratedCount);
                client.player.sendOverlayMessage(Component.literal(msg));
            }
        }
    }

    private void releaseLocalLock(Minecraft client) {
        if (!baking && activeScreen == null) {
            return;
        }
        baking = false;
        if (client.player != null) {
            client.player.setXRot(savedPitch);
        }
        if (client.options != null) {
            int restored = Math.max(2, Math.min(MAX_RENDER_DISTANCE, savedRenderDistance));
            client.options.renderDistance().set(restored);
        }
        if (activeScreen != null) {
            activeScreen = null;
            client.setScreenAndShow(null);
        }
    }

    private static void unlockRenderDistanceCap(Options options, int newMax) {
        try {
            OptionInstance<Integer> rd = options.renderDistance();
            OptionInstance.IntRange expanded = new OptionInstance.IntRange(2, newMax);

            Field valuesField = OptionInstance.class.getDeclaredField("values");
            valuesField.setAccessible(true);
            valuesField.set(rd, expanded);

            Field codecField = OptionInstance.class.getDeclaredField("codec");
            codecField.setAccessible(true);
            codecField.set(rd, expanded.codec());

            if (rd.get() > newMax) {
                rd.set(newMax);
            }
            LOGGER.info("ChunkBake capped render distance range to 2..{} chunks.", newMax);
        } catch (ReflectiveOperationException e) {
            LOGGER.warn("Could not adjust OptionInstance renderDistance range", e);
        }
    }
}
