package com.fiskmods.heroes.client.gui;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 1.7.10 {@code GuiDisguise} port for {@code SHAPE_SHIFTING} heroes.
 * <p>
 * Allows entering a target player username to disguise as, clearing the disguise,
 * or picking from recently used names. Wave 4 hooks {@link #ON_SUBMIT} to send the
 * {@code DisguisePayload} packet to the server.
 */
public class DisguiseScreen extends Screen {
    /**
     * Callback invoked when the user confirms a disguise username (or {@code ""} to clear).
     * Wired by Wave 4 networking to send {@code DisguisePayload}.
     */
    public static Consumer<String> ON_SUBMIT;

    public static final List<String> RECENTLY_USED = new ArrayList<>();
    private static final int MAX_RECENT = 10;

    private static final Map<String, ResourceLocation> SKIN_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> PENDING_LOOKUPS = ConcurrentHashMap.newKeySet();

    private EditBox nameField;
    private Button applyButton;

    public DisguiseScreen() {
        super(Component.translatable("gui.disguise"));
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        String current = "";
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (mc.player != null) {
            HeroEntityData data = mc.player.getData(ModAttachments.HERO_DATA);
            String d = data.getString("fiskheroes:disguise");
            if (d != null && !d.isEmpty()) {
                current = d;
            }
        }

        this.nameField = new EditBox(this.font, centerX - 100, centerY - 38, 200, 20, Component.translatable("gui.disguise"));
        this.nameField.setMaxLength(16);
        this.nameField.setValue(current);
        this.nameField.setResponder(text -> {
            if (this.applyButton != null) {
                this.applyButton.active = text != null && !text.trim().isEmpty();
            }
        });
        this.addRenderableWidget(this.nameField);
        this.setInitialFocus(this.nameField);

        this.applyButton = Button.builder(Component.translatable("gui.done"), btn -> submit(this.nameField.getValue()))
                .bounds(centerX - 100, centerY - 10, 64, 20)
                .build();
        this.applyButton.active = !current.trim().isEmpty();
        this.addRenderableWidget(this.applyButton);

        this.addRenderableWidget(Button.builder(Component.literal("Clear"), btn -> submit(""))
                .bounds(centerX - 32, centerY - 10, 64, 20)
                .build());

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, btn -> this.onClose())
                .bounds(centerX + 36, centerY - 10, 64, 20)
                .build());

        int btnY = centerY + 20;
        int shown = Math.min(RECENTLY_USED.size(), 6);
        for (int i = 0; i < shown; i++) {
            int idx = RECENTLY_USED.size() - 1 - i;
            String recent = RECENTLY_USED.get(idx);
            int col = i % 2;
            int row = i / 2;
            this.addRenderableWidget(Button.builder(Component.literal(recent), btn -> {
                        this.nameField.setValue(recent);
                        submit(recent);
                    })
                    .bounds(centerX - 100 + col * 102, btnY + row * 22, 98, 20)
                    .build());
        }
    }

    private void submit(String rawName) {
        String trimmed = rawName == null ? "" : rawName.trim();
        if (!trimmed.isEmpty()) {
            RECENTLY_USED.remove(trimmed);
            RECENTLY_USED.add(trimmed);
            while (RECENTLY_USED.size() > MAX_RECENT) {
                RECENTLY_USED.remove(0);
            }
            resolveDisguiseSkin(trimmed);
        }
        if (ON_SUBMIT != null) {
            ON_SUBMIT.accept(trimmed);
        }
        this.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && this.nameField != null) {
            String v = this.nameField.getValue();
            if (v != null && !v.trim().isEmpty()) {
                submit(v);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        graphics.drawCenteredString(this.font, this.title, centerX, centerY - 62, 0xFFFFFF);
        if (!RECENTLY_USED.isEmpty()) {
            graphics.drawCenteredString(this.font, Component.literal("Recent"), centerX, centerY + 11, 0xA0A0A0);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /**
     * Resolves and caches a player skin texture asynchronously for the given disguise username.
     * Immediately returns the cached texture if ready, otherwise a deterministic default skin
     * while {@link SkullBlockEntity#fetchGameProfile(String)} + {@code SkinManager#getOrLoad} completes.
     */
    public static ResourceLocation resolveDisguiseSkin(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        String trimmed = username.trim();
        String key = trimmed.toLowerCase(Locale.ROOT);
        ResourceLocation cached = SKIN_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        if (PENDING_LOOKUPS.add(key)) {
            SkullBlockEntity.fetchGameProfile(trimmed).whenComplete((optProfile, err) -> {
                if (err != null || optProfile == null || optProfile.isEmpty()) {
                    PENDING_LOOKUPS.remove(key);
                    return;
                }
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> mc.getSkinManager().getOrLoad(optProfile.get()).whenComplete((PlayerSkin skin, Throwable skinErr) -> {
                    if (skinErr == null && skin != null && skin.texture() != null) {
                        SKIN_CACHE.put(key, skin.texture());
                    }
                    PENDING_LOOKUPS.remove(key);
                }));
            });
        }
        UUID offlineUuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + key).getBytes(StandardCharsets.UTF_8));
        return DefaultPlayerSkin.get(offlineUuid).texture();
    }

    /**
     * Returns the active disguise username for the entity (taking {@code shape_shift_timer}
     * midpoint transition into account), or {@code null} when not disguised.
     */
    public static String getActiveDisguise(LivingEntity entity, float partialTick) {
        if (entity == null) return null;
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        float timer = data.getInterpolatedFloat("fiskheroes:shape_shift_timer", partialTick);
        String name;
        if (timer > 0.01F) {
            name = timer > 0.5F
                    ? data.getString("fiskheroes:shape_shifting_from")
                    : data.getString("fiskheroes:shape_shifting_to");
            if (name == null || name.isBlank()) {
                name = data.getString("fiskheroes:disguise");
            }
        } else {
            name = data.getString("fiskheroes:disguise");
        }
        return (name != null && !name.isBlank()) ? name.trim() : null;
    }

    /**
     * Returns the smooth suit visibility factor under shape-shifting ({@code 1.0} = full suit visible,
     * {@code 0.0} = completely hidden under disguise).
     */
    public static float getSuitVisibilityForDisguise(LivingEntity entity, float partialTick) {
        if (entity == null) return 1.0F;
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        String disguise = data.getString("fiskheroes:disguise");
        float timer = data.getInterpolatedFloat("fiskheroes:shape_shift_timer", partialTick);
        if (timer > 0.01F) {
            String from = data.getString("fiskheroes:shape_shifting_from");
            String to = data.getString("fiskheroes:shape_shifting_to");
            boolean hasFrom = from != null && !from.isBlank();
            boolean hasTo = to != null && !to.isBlank();
            if (hasFrom && hasTo) return 0.0F;
            if (hasTo) return timer > 0.5F ? (timer - 0.5F) * 2.0F : 0.0F;
            if (hasFrom) return timer > 0.5F ? 0.0F : (0.5F - timer) * 2.0F;
        }
        return (disguise != null && !disguise.isBlank()) ? 0.0F : 1.0F;
    }
}
