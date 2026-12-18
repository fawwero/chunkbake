package com.chunkbake;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public class ChunkBakeScreen extends Screen {
    public ChunkBakeScreen() {
        super(Component.literal("Не двигайтесь, майнкрафт прогружает чанки"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (KeyMappingHelper.isActiveAndMatches(ChunkBakeClient.TOGGLE_KEY, event)) {
            ChunkBakeClient.getInstance().requestStop();
            return true;
        }
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        ChunkBakeClient mod = ChunkBakeClient.getInstance();
        int done = mod.getProcessedCount();
        int total = mod.getTargetTotal();
        int newlyGenerated = mod.getNewlyGeneratedCount();
        int skipped = mod.getSkippedCount();
        int elapsedSec = mod.getElapsedSec();
        double pct = total > 0 ? Math.min(100.0, (done * 100.0) / total) : 0.0;

        int cx = this.width / 2;
        int cy = this.height / 2;

        super.extractRenderState(graphics);

        graphics.centeredText(
                this.font,
                Component.literal("§e§lНе двигайтесь, майнкрафт прогружает чанки"),
                cx,
                cy - 44,
                0xFFFFFFFF
        );

        String progressLine = String.format(
                Locale.ROOT,
                "Прогружено: §a%d §f/ §b%d §7(%.1f%%)",
                done, total, pct
        );
        graphics.centeredText(this.font, Component.literal(progressLine), cx, cy - 22, 0xFFEAEAEA);

        int filled = (int) Math.round((pct / 100.0) * 28.0);
        StringBuilder bar = new StringBuilder("§8[§a");
        for (int i = 0; i < 28; i++) {
            if (i == filled) {
                bar.append("§7");
            }
            bar.append(i < filled ? "█" : "░");
        }
        bar.append("§8]");
        graphics.centeredText(this.font, Component.literal(bar.toString()), cx, cy - 6, 0xFFFFFFFF);

        String detailLine = String.format(
                Locale.ROOT,
                "§7Новых: §f%d §7| Уже было: §f%d §7| Время: §f%d сек",
                newlyGenerated, skipped, elapsedSec
        );
        graphics.centeredText(this.font, Component.literal(detailLine), cx, cy + 12, 0xFFC0C0C0);

        graphics.centeredText(
                this.font,
                Component.literal("§7Нажмите §f[" + ChunkBakeClient.TOGGLE_KEY.getTranslatedKeyMessage().getString() + "]§7, чтобы остановить и сохранить"),
                cx,
                cy + 30,
                0xFFCCCCCC
        );
    }
}
