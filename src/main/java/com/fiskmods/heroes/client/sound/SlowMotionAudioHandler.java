package com.fiskmods.heroes.client.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import javax.annotation.Nullable;
import java.util.concurrent.CompletableFuture;

/**
 * 1:1 port of FiskHeroes 1.7.10 slow-motion sound pitch shifting: scales played sound pitch
 * proportionally to {@code tickRate / 20.0F} (clamped to {@code [0.5, 1.0]}) while world tickrate
 * is slowed by Slow Motion.
 */
public class SlowMotionAudioHandler {

    @SubscribeEvent
    public void onPlaySound(PlaySoundEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float rate = mc.level.tickRateManager().tickrate();
        if (rate >= 19.9F) return;

        SoundInstance orig = event.getSound();
        boolean isHeroMoving = orig instanceof HeroMovingSound;
        if (orig == null
                || (orig instanceof TickableSoundInstance && !isHeroMoving)
                || orig instanceof SlowMoSoundWrapper
                || orig.getSource() == SoundSource.MUSIC
                || orig.getSource() == SoundSource.RECORDS
                || orig.getLocation().getPath().contains("slow_motion")) {
            return;
        }

        float pitchScale = Mth.clamp(rate / 20.0F, 0.5F, 1.0F);
        if (orig instanceof TickableSoundInstance tickable) {
            event.setSound(new SlowMoTickableSoundWrapper(tickable, pitchScale));
        } else {
            event.setSound(new SlowMoSoundWrapper(orig, pitchScale));
        }
    }

    private static class SlowMoSoundWrapper implements SoundInstance {
        protected final SoundInstance delegate;
        protected final float pitchScale;

        SlowMoSoundWrapper(SoundInstance delegate, float pitchScale) {
            this.delegate = delegate;
            this.pitchScale = pitchScale;
        }

        @Override
        public ResourceLocation getLocation() { return delegate.getLocation(); }

        @Nullable
        @Override
        public WeighedSoundEvents resolve(SoundManager manager) { return delegate.resolve(manager); }

        @Override
        public Sound getSound() { return delegate.getSound(); }

        @Override
        public SoundSource getSource() { return delegate.getSource(); }

        @Override
        public boolean isLooping() { return delegate.isLooping(); }

        @Override
        public boolean isRelative() { return delegate.isRelative(); }

        @Override
        public int getDelay() { return delegate.getDelay(); }

        @Override
        public float getVolume() { return delegate.getVolume(); }

        @Override
        public float getPitch() { return delegate.getPitch() * pitchScale; }

        @Override
        public double getX() { return delegate.getX(); }

        @Override
        public double getY() { return delegate.getY(); }

        @Override
        public double getZ() { return delegate.getZ(); }

        @Override
        public Attenuation getAttenuation() { return delegate.getAttenuation(); }

        @Override
        public boolean canStartSilent() { return delegate.canStartSilent(); }

        @Override
        public boolean canPlaySound() { return delegate.canPlaySound(); }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary soundBuffers, Sound sound, boolean looping) {
            return delegate.getStream(soundBuffers, sound, looping);
        }
    }

    private static final class SlowMoTickableSoundWrapper extends SlowMoSoundWrapper implements TickableSoundInstance {
        private final TickableSoundInstance tickable;

        SlowMoTickableSoundWrapper(TickableSoundInstance delegate, float pitchScale) {
            super(delegate, pitchScale);
            this.tickable = delegate;
        }

        @Override
        public boolean isStopped() {
            return tickable.isStopped();
        }

        @Override
        public void tick() {
            tickable.tick();
        }

        @Override
        public float getPitch() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                float rate = mc.level.tickRateManager().tickrate();
                if (rate < 19.9F) {
                    return delegate.getPitch() * Mth.clamp(rate / 20.0F, 0.5F, 1.0F);
                }
                return delegate.getPitch();
            }
            return delegate.getPitch() * pitchScale;
        }
    }
}
