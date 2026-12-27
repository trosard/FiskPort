package com.fiskmods.heroes.pack.accessor.entity;

import com.fiskmods.heroes.common.entity.EntityTentacle;
import net.minecraft.util.Mth;

import java.util.Locale;

/**
 * 1:1 port of Fisk's Superheroes 1.7.10 {@code JSTentacle}.
 * Exposes tentacle index, caster, and interpolated grab/strike/anchor timers to HeroPack scripts.
 */
public class JSTentacle extends JSEntity {
    public static final JSTentacle NULL = new Null();
    private final EntityTentacle tentacle;

    public JSTentacle(EntityTentacle tentacle) {
        super(tentacle);
        this.tentacle = tentacle;
    }

    public static JSTentacle wrap(EntityTentacle tentacle) {
        return tentacle != null ? new JSTentacle(tentacle) : NULL;
    }

    @Override
    public String type() {
        return "TENTACLE";
    }

    @Override
    public boolean is(String type) {
        if (type != null && "TENTACLE".equals(type.toUpperCase(Locale.ROOT))) {
            return true;
        }
        return super.is(type);
    }

    @Override
    public JSEntity as(String type) {
        if (type != null && "TENTACLE".equals(type.toUpperCase(Locale.ROOT))) {
            return this;
        }
        return super.as(type);
    }

    @Override
    public JSEntity getCaster() {
        return tentacle != null ? JSEntity.wrap(tentacle.getCaster()) : JSEntity.NULL;
    }

    public int getIndex() {
        return tentacle != null ? tentacle.getIndex() : 0;
    }

    public float getAnchorTimer() {
        return tentacle != null ? Mth.lerp(getRenderPartialTick(), tentacle.prevAnchorTimer, tentacle.anchorTimer) : 0.0F;
    }

    public float getGrabTimer() {
        return tentacle != null ? Mth.lerp(getRenderPartialTick(), tentacle.prevGrabTimer, tentacle.grabTimer) : 0.0F;
    }

    public float getStrikeTimer() {
        return tentacle != null ? Mth.lerp(getRenderPartialTick(), tentacle.prevStrikeTimer, tentacle.strikeTimer) : 0.0F;
    }

    private static final class Null extends JSTentacle {
        private Null() {
            super(null);
        }

        @Override
        public JSEntity getCaster() {
            return JSEntity.NULL;
        }

        @Override
        public int getIndex() {
            return 0;
        }

        @Override
        public float getAnchorTimer() {
            return 0.0F;
        }

        @Override
        public float getGrabTimer() {
            return 0.0F;
        }

        @Override
        public float getStrikeTimer() {
            return 0.0F;
        }
    }
}
