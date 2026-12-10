package com.example.donutalerts;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DonutPayAlertsClient implements ClientModInitializer {

    private static final Pattern PAY_PATTERN = Pattern.compile(
        "(?i)([a-zA-Z0-9_]{3,16})\\s+paid\\s+you\\s+\\$([0-9,.]+)([kmb]?)"
    );

    private static String activeSender = "";
    private static String activeAmountText = "";
    private static int alertTier = 0; // 1: 1M+, 2: 100M, 3: 500M Jackpot, 4: 1B Nuke, 5: 10B Black Hole
    private static long alertStartTime = 0;
    private static long alertEndTime = 0;
    private static final Random random = new Random();

    private static final Map<String, Double> donorTotals = new LinkedHashMap<>();

    private static class Particle {
        float x, y, vx, vy;
        int color, size;
        Particle(float x, float y, float vx, float vy, int color, int size) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy;
            this.color = color; this.size = size;
        }
    }
    private static final List<Particle> particles = new ArrayList<>();

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            parseChatMessage(message.getString());
        });

        HudRenderCallback.EVENT.register(this::renderAlertHud);
    }

    private void parseChatMessage(String rawText) {
        String cleanText = rawText.replaceAll("§[0-9a-fk-or]", "");
        Matcher matcher = PAY_PATTERN.matcher(cleanText);

        if (matcher.find()) {
            String sender = matcher.group(1);
            String numberPart = matcher.group(2).replace(",", "");
            String suffix = matcher.group(3).toLowerCase();

            try {
                double amount = Double.parseDouble(numberPart);
                if (suffix.equals("k")) amount *= 1_000;
                else if (suffix.equals("m")) amount *= 1_000_000;
                else if (suffix.equals("b")) amount *= 1_000_000_000;

                String formatted = "$" + matcher.group(2) + suffix.toUpperCase();
                recordDonation(sender, amount);
                triggerAlert(sender, formatted, amount);
            } catch (NumberFormatException ignored) {}
        }
    }

    private void recordDonation(String sender, double amount) {
        donorTotals.merge(sender, amount, Double::sum);
    }

    private String formatCompactMoney(double value) {
        if (value >= 1_000_000_000.0) {
            return String.format("$%.2fB", value / 1_000_000_000.0);
        } else if (value >= 1_000_000.0) {
            return String.format("$%.1fM", value / 1_000_000.0);
        } else if (value >= 1_000.0) {
            return String.format("$%.1fK", value / 1_000.0);
        }
        return String.format("$%.0f", value);
    }

    private void triggerAlert(String sender, String formattedAmount, double amount) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || amount < 1_000_000) return;

        activeSender = sender;
        activeAmountText = formattedAmount;
        alertStartTime = System.currentTimeMillis();
        particles.clear();

        int w = client.getWindow().getGuiScaledWidth();
        int h = client.getWindow().getGuiScaledHeight();

        if (amount >= 10_000_000_000.0) {
            alertTier = 5;
            alertEndTime = alertStartTime + 8000;
            client.player.playSound(SoundEvents.END_PORTAL_SPAWN, 1.0f, 0.5f);
            client.player.playSound(SoundEvents.WITHER_SPAWN, 0.8f, 0.6f);
            for (int i = 0; i < 120; i++) {
                particles.add(new Particle(random.nextInt(w), random.nextInt(h), 0, 0, 0xFFAA00FF, 3));
            }
        } else if (amount >= 1_000_000_000.0) {
            alertTier = 4;
            alertEndTime = alertStartTime + 6500;
            client.player.playSound(SoundEvents.TNT_PRIMED, 1.0f, 0.8f);
            client.player.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.0f, 0.6f);
            client.player.playSound(SoundEvents.ENDER_DRAGON_GROWL, 0.9f, 0.7f);
        } else if (amount >= 500_000_000.0) {
            alertTier = 3;
            alertEndTime = alertStartTime + 5500;
            client.player.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.2f);
            client.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f, 1.5f);
        } else if (amount >= 100_000_000.0) {
            alertTier = 2;
            alertEndTime = alertStartTime + 5000;
            client.player.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.0f, 1.0f);
            client.player.playSound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0f, 1.1f);
            spawnFireworkBurst(w / 2f, h / 2f);
            spawnFireworkBurst(w / 4f, h / 3f);
            spawnFireworkBurst(w * 3f / 4f, h / 3f);
        } else {
            alertTier = 1;
            alertEndTime = alertStartTime + 4000;
            client.player.playSound(SoundEvents.PLAYER_LEVELUP, 0.9f, 1.3f);
        }
    }

    private void spawnFireworkBurst(float cx, float cy) {
        int[] colors = {0xFFFF0055, 0xFF00FFAA, 0xFFFFDD00, 0xFF00AAFF, 0xFFFF55FF};
        int c = colors[random.nextInt(colors.length)];
        for (int i = 0; i < 45; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            float speed = 1.0f + random.nextFloat() * 4.5f;
            particles.add(new Particle(cx, cy, (float) Math.cos(angle) * speed, (float) Math.sin(angle) * speed, c, 3));
        }
    }

    private void renderAlertHud(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        int w = client.getWindow().getGuiScaledWidth();
        int h = client.getWindow().getGuiScaledHeight();

        if (!donorTotals.isEmpty()) {
            renderDonorLeaderboard(graphics, client);
        }

        long now = System.currentTimeMillis();
        if (now > alertEndTime || alertTier == 0) return;

        long elapsed = now - alertStartTime;
        switch (alertTier) {
            case 1 -> renderCornerToast(graphics, client, w, elapsed);
            case 2 -> renderFireworks(graphics, client, w, h, elapsed);
            case 3 -> renderJackpot(graphics, client, w, h, elapsed);
            case 4 -> renderNuke(graphics, client, w, h, elapsed);
            case 5 -> renderBlackHole(graphics, client, w, h, elapsed);
        }
    }

    private void renderDonorLeaderboard(GuiGraphics gui, Minecraft client) {
        List<Map.Entry<String, Double>> topDonors = donorTotals.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(5)
                .toList();

        int x = 10;
        int y = 12;
        int boxW = 152;
        int boxH = 18 + (topDonors.size() * 12);

        gui.fill(x, y, x + boxW, y + boxH, 0xAA101018);
        gui.fill(x, y, x + boxW, y + 14, 0xCCFF0055);
        gui.drawString(client.font, Component.literal("🏆 EN ÇOK BAĞIŞ ATANLAR"), x + 6, y + 3, 0xFFFFFF, true);

        int rowY = y + 17;
        int rank = 1;
        for (Map.Entry<String, Double> entry : topDonors) {
            String medal = switch (rank) {
                case 1 -> "§6#1 ";
                case 2 -> "§7#2 ";
                case 3 -> "§c#3 ";
                default -> "§f#" + rank + " ";
            };
            String line = medal + entry.getKey() + " §a" + formatCompactMoney(entry.getValue());
            gui.drawString(client.font, Component.literal(line), x + 6, rowY, 0xFFFFFF, true);
            rowY += 12;
            rank++;
        }
    }

    private void renderCornerToast(GuiGraphics gui, Minecraft client, int w, long elapsed) {
        int boxW = 150;
        int slideOffset = (elapsed < 300) ? (int) ((300 - elapsed) * 0.5) : 0;
        int x = w - boxW - 10 + slideOffset;
        int y = 12;

        gui.fill(x, y, x + boxW, y + 32, 0xCC1A1A2E);
        gui.fill(x, y, x + 4, y + 32, 0xFF00F5D4);
        gui.drawString(client.font, Component.literal("💸 PARA GELDİ!"), x + 10, y + 5, 0x00F5D4, true);
        gui.drawString(client.font, Component.literal(activeSender + ": " + activeAmountText), x + 10, y + 18, 0xFFFFFF, true);
    }

    private void renderFireworks(GuiGraphics gui, Minecraft client, int w, int h, long elapsed) {
        if (elapsed % 1200 < 30 && particles.size() < 200) {
            spawnFireworkBurst(random.nextInt(w - 80) + 40, random.nextInt(h / 2) + 30);
        }
        for (Particle p : particles) {
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.08f;
            gui.fill((int) p.x, (int) p.y, (int) p.x + p.size, (int) p.y + p.size, p.color);
        }
        drawCenterBanner(gui, client, w / 2, 45, "🎆 100M+ HAVAİ FİŞEK ŞOVU! 🎆", 0xFFFFD700, 1.5f);
    }

    private void renderJackpot(GuiGraphics gui, Minecraft client, int w, int h, long elapsed) {
        int cx = w / 2;
        int cy = h / 2 - 20;

        gui.fill(cx - 85, cy - 45, cx + 85, cy + 45, 0xEEB8860B);
        gui.fill(cx - 78, cy - 38, cx + 78, cy + 38, 0xFF220000);
        gui.drawCenteredString(client.font, Component.literal("🎰 MEGA JACKPOT 🎰"), cx, cy - 32, 0xFFFF55);

        String s1 = elapsed < 1500 ? String.valueOf(random.nextInt(9) + 1) : "7";
        String s2 = elapsed < 2200 ? String.valueOf(random.nextInt(9) + 1) : "7";
        String s3 = elapsed < 2900 ? String.valueOf(random.nextInt(9) + 1) : "7";

        for (int i = -1; i <= 1; i++) {
            int slotX = cx + (i * 42);
            gui.fill(slotX - 16, cy - 15, slotX + 16, cy + 15, 0xFFFFFFFF);
            String num = (i == -1) ? s1 : (i == 0 ? s2 : s3);
            gui.drawCenteredString(client.font, Component.literal("§c§l" + num), slotX, cy - 4, 0xFF0000);
        }

        gui.drawCenteredString(client.font, Component.literal(activeSender + " -> " + activeAmountText), cx, cy + 23, 0x55FF55);
    }

    private void renderNuke(GuiGraphics gui, Minecraft client, int w, int h, long elapsed) {
        int cx = w / 2;
        int cy = h / 2;

        if (elapsed < 1000) {
            float progress = elapsed / 1000f;
            int bombY = (int) (progress * cy);
            float scale = 1.0f + progress * 2.5f;
            gui.pose().pushMatrix();
            gui.pose().translate(cx, bombY);
            gui.pose().scale(scale, scale);
            gui.fill(-12, -20, 12, 15, 0xFF333333);
            gui.fill(-15, -24, 15, -18, 0xFFFF0000);
            gui.drawCenteredString(client.font, Component.literal("☢"), 0, -6, 0xFFFF00);
            gui.pose().popMatrix();
        } else {
            long impactTime = elapsed - 1000;
            int shakeX = impactTime < 1500 ? random.nextInt(24) - 12 : 0;
            int shakeY = impactTime < 1500 ? random.nextInt(24) - 12 : 0;

            if (impactTime < 600) {
                int alpha = (int) ((1.0f - (impactTime / 600f)) * 230);
                gui.fill(0, 0, w, h, (alpha << 24) | 0xFFAA00);
            }

            gui.pose().pushMatrix();
            gui.pose().translate(cx + shakeX, cy - 20 + shakeY);
            gui.pose().scale(2.2f, 2.2f);
            gui.drawCenteredString(client.font, Component.literal("☢ TACTICAL NUKE! ☢"), 0, -10, 0xFFFF3300);
            gui.drawCenteredString(client.font, Component.literal(activeSender + " (" + activeAmountText + ")"), 0, 5, 0xFFFFFF);
            gui.pose().popMatrix();
        }
    }

    private void renderBlackHole(GuiGraphics gui, Minecraft client, int w, int h, long elapsed) {
        int cx = w / 2;
        int cy = h / 2;

        gui.fill(0, 0, w, h, 0x66050011);

        for (Particle p : particles) {
            float dx = cx - p.x;
            float dy = cy - p.y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist < 15) {
                p.x = random.nextInt(w);
                p.y = random.nextInt(h);
            } else {
                p.x += (dx / dist) * 4.5f - (dy / dist) * 2.5f;
                p.y += (dy / dist) * 4.5f + (dx / dist) * 2.5f;
            }
            gui.fill((int) p.x, (int) p.y, (int) p.x + 3, (int) p.y + 3, 0xFFD055FF);
        }

        int radius = Math.min(65, (int) (elapsed / 25));
        gui.fill(cx - radius - 6, cy - radius - 6, cx + radius + 6, cy + radius + 6, 0xAA8A2BE2);
        gui.fill(cx - radius, cy - radius, cx + radius, cy + radius, 0xFF000000);

        drawCenterBanner(gui, client, cx, cy - radius - 28, "🌌 KARA DELİK AÇILDI! (10B+) 🌌", 0xFFE0AAFF, 1.8f);
        drawCenterBanner(gui, client, cx, cy + radius + 14, activeSender + " -> " + activeAmountText, 0xFFFFFF, 1.5f);
    }

    private void drawCenterBanner(GuiGraphics gui, Minecraft client, int x, int y, String text, int color, float scale) {
        gui.pose().pushMatrix();
        gui.pose().translate(x, y);
        gui.pose().scale(scale, scale);
        gui.drawCenteredString(client.font, Component.literal(text), 0, 0, color);
        gui.pose().popMatrix();
    }
}
