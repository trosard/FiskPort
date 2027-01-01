package com.fiskmods.heroes.client.sound;

import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Port of Fisk's Superheroes 1.7.10 MovingSoundEvent.
 * Follows entities, supports looping audio, fade-in/fade-out, dynamic JS volume/pitch expressions,
 * and all 24 `events/sounds/funcs/*.js` continuePlaying(entity, sound) overrides.
 */
public class HeroMovingSound extends AbstractTickableSoundInstance {
    private static final Map<String, HeroMovingSound> ACTIVE_LOOPS = new ConcurrentHashMap<>();

    private final Entity entity;
    private final HeroSoundRegistry.SoundSpec spec;
    private final boolean isBeam;
    private final String loopKey;
    private final Object context;
    private final JSSoundProxy proxy = new JSSoundProxy();

    private int ticks = 0;
    private int fade = 0;
    private float volumeF = 1.0F;
    private float pitchF = -1.0F;
    private float soundRangeF = 1.0F;

    public HeroMovingSound(Entity entity, HeroSoundRegistry.SoundSpec spec, boolean isBeam) {
        this(entity, spec, isBeam, null);
    }

    public HeroMovingSound(Entity entity, HeroSoundRegistry.SoundSpec spec, boolean isBeam, Object context) {
        super(com.fiskmods.heroes.common.sound.ModSounds.getOrCreateVariable(spec.sound),
                SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.entity = entity;
        this.spec = spec;
        this.isBeam = isBeam;
        this.loopKey = entity.getId() + "|" + spec.id;
        this.context = context;
        this.looping = spec.loop;
        this.delay = 0; // Initial delay is scheduled via SoundManager.playDelayed in playOrRefresh
        this.attenuation = Attenuation.LINEAR;

        this.x = entity.getX();
        this.y = entity.getY();
        this.z = entity.getZ();

        if (spec.overrideFunc == null) {
            this.volumeF = spec.volume.get(entity);
            this.pitchF = spec.pitch.get(entity);
        }
        this.volume = Math.max(0.01F, this.volumeF * (spec.fadeIn > 0 ? 0.05F : 1.0F));
        this.pitch = Mth.clamp(this.pitchF > 0 ? this.pitchF : 1.0F, 0.1F, 2.5F);
    }

    @Override
    public boolean canStartSilent() {
        return spec.loop || spec.fadeIn > 0;
    }

    public static void playOrRefresh(Entity entity, HeroSoundRegistry.SoundSpec spec, boolean isBeam) {
        if (entity == null || spec == null) return;
        String key = entity.getId() + "|" + spec.id;
        if (spec.loop) {
            HeroMovingSound existing = ACTIVE_LOOPS.get(key);
            if (existing != null && !existing.isStopped()) {
                if (existing.fade > 0) {
                    existing.fade = 0;
                    existing.ticks = 0;
                }
                return;
            }
        }
        HeroMovingSound inst = new HeroMovingSound(entity, spec, isBeam);
        if (spec.loop) {
            ACTIVE_LOOPS.put(key, inst);
        }
        if (spec.delay > 0) {
            Minecraft.getInstance().getSoundManager().playDelayed(inst, spec.delay);
        } else {
            Minecraft.getInstance().getSoundManager().play(inst);
        }
    }

    public static void clearAll() {
        ACTIVE_LOOPS.clear();
    }

    public float getFadeProgress() {
        if (fade > 0 && spec.fadeOut > 0) {
            return Mth.clamp((float) fade / spec.fadeOut, 0.0F, 1.0F);
        }
        if (spec.fadeIn > 0 && ticks < spec.fadeIn) {
            return Mth.clamp((float) ticks / spec.fadeIn, 0.0F, 1.0F);
        }
        return 1.0F;
    }

    @Override
    public void tick() {
        if (entity == null || entity.isRemoved()) {
            finish();
            return;
        }
        ticks++;

        boolean keepPlaying = true;
        if (spec.overrideFunc != null) {
            try {
                Object res = spec.overrideFunc.call(null, JSEntity.wrap(entity), proxy);
                keepPlaying = !(res instanceof Boolean b) || b;
            } catch (Throwable ignored) {
                keepPlaying = false;
            }
        }
        if (keepPlaying && ticks > 4) {
            keepPlaying = spec.continueCondition.test(entity);
        }

        // 4-tick startup grace window so client interpolation lag never kills newly triggered loops
        if (ticks <= 4) {
            keepPlaying = true;
        }

        if (!keepPlaying && fade == 0) {
            if (spec.fadeOut <= 0) {
                finish();
                return;
            }
            fade = spec.fadeOut;
        }

        if (fade > 0) {
            fade--;
            if (fade <= 0) {
                finish();
                return;
            }
        }

        if (spec.overrideFunc == null) {
            this.volumeF = spec.volume.get(entity);
            if (spec.loop || this.pitchF < 0.0F) {
                this.pitchF = spec.pitch.get(entity);
            }
        }

        float rangeScale = soundRangeF != 1.0F ? Math.max(0.0F, soundRangeF) : 1.0F;
        this.volume = Mth.clamp(this.volumeF * getFadeProgress() * rangeScale, 0.0F, 4.0F);
        this.pitch = Mth.clamp(this.pitchF > 0.0F ? this.pitchF : 1.0F, 0.1F, 2.5F);
        updatePosition();
    }

    private void updatePosition() {
        if (spec.isStatic) return;
        Minecraft mc = Minecraft.getInstance();
        if (isBeam && entity != mc.player && mc.player != null) {
            Vec3 look = entity.getLookAngle();
            double len = Math.max(4.0, entity.getData(ModAttachments.HERO_DATA).getDouble("fiskheroes:heat_vision_length"));
            Vec3 src = entity.getEyePosition();
            Vec3 dst = src.add(look.scale(len));
            Vec3 seg = dst.subtract(src);
            double segLenSq = seg.lengthSqr();
            if (segLenSq > 1e-4) {
                double t = Mth.clamp(mc.player.getEyePosition().subtract(src).dot(seg) / segLenSq, 0.0, 1.0);
                Vec3 nearest = src.add(seg.scale(t));
                this.x = nearest.x;
                this.y = nearest.y;
                this.z = nearest.z;
                return;
            }
        }
        this.x = entity.getX();
        this.y = entity.getY();
        this.z = entity.getZ();
    }

    private void finish() {
        ACTIVE_LOOPS.remove(loopKey, this);
        this.stop();
    }

    public final class JSSoundProxy {
        public String id() { return spec.id; }
        public Object context() { return context; }
        public int ticksPlaying() { return ticks; }
        public float fadeProgress() { return getFadeProgress(); }
        public float volume() { return volumeF; }
        public float pitch() { return pitchF > 0.0F ? pitchF : 1.0F; }
        public float range() { return soundRangeF; }
        public void setVolume(double v) { volumeF = (float) v; }
        public void setPitch(double p) { pitchF = (float) p; }
        public void setRange(double r) {
            if (Double.isFinite(r)) {
                soundRangeF = Math.max(0.0F, (float) r);
            }
        }
    }
}
