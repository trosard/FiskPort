package com.fiskmods.heroes.pack.accessor.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

import java.util.Objects;

/**
 * Nashorn-friendly wrapper around Minecraft 1.21.1 {@link Team} / {@link PlayerTeam},
 * matching FiskHeroes 1.7.10 {@code JSTeam} so scripts like {@code entity.team().name()}
 * never throw NPE or TypeError.
 */
public class JSTeam {
    public static final JSTeam NULL = new Null();
    private final Team team;

    public JSTeam(Team team) {
        this.team = team;
    }

    public static JSTeam wrap(Team team) {
        return team != null ? new JSTeam(team) : NULL;
    }

    public Team unwrap() {
        return team;
    }

    public boolean exists() {
        return team != null;
    }

    public boolean matches(JSTeam other) {
        if (other == null) return false;
        if (!exists() && !other.exists()) return true;
        if (!exists() || !other.exists()) return false;
        return name().equals(other.name());
    }

    public String name() {
        return team != null ? team.getName() : "null";
    }

    public String displayName() {
        if (team instanceof PlayerTeam pt) {
            return pt.getDisplayName().getString();
        }
        return name();
    }

    public String color() {
        if (team == null) return ChatFormatting.RESET.getName();
        ChatFormatting fmt = team.getColor();
        return fmt != null ? fmt.getName() : ChatFormatting.RESET.getName();
    }

    public String prefix() {
        if (team instanceof PlayerTeam pt) {
            return pt.getPlayerPrefix().getString();
        }
        return "";
    }

    public String suffix() {
        if (team instanceof PlayerTeam pt) {
            return pt.getPlayerSuffix().getString();
        }
        return "";
    }

    public boolean isFriendlyFire() {
        return team == null || team.isAllowFriendlyFire();
    }

    public boolean allowsFriendlyFire() {
        return isFriendlyFire();
    }

    public boolean canSeeFriendlyInvisibles() {
        return team != null && team.canSeeFriendlyInvisibles();
    }

    public String formatText(String text) {
        if (text == null) return "";
        if (team == null) return text;
        return team.getFormattedName(Component.literal(text)).getString();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj instanceof JSTeam other) {
            return this.exists() == other.exists() && Objects.equals(this.name(), other.name());
        }
        if (obj instanceof String s) {
            return this.name().equals(s);
        }
        return false;
    }

    @Override
    public int hashCode() {
        return Objects.hash(exists(), name());
    }

    @Override
    public String toString() {
        return name();
    }

    private static final class Null extends JSTeam {
        Null() {
            super(null);
        }

        @Override
        public boolean exists() {
            return false;
        }

        @Override
        public boolean matches(JSTeam other) {
            return other == this || (other != null && !other.exists());
        }

        @Override
        public String name() {
            return "null";
        }

        @Override
        public String displayName() {
            return "null";
        }

        @Override
        public String color() {
            return ChatFormatting.RESET.getName();
        }

        @Override
        public String prefix() {
            return "";
        }

        @Override
        public String suffix() {
            return "";
        }

        @Override
        public boolean isFriendlyFire() {
            return true;
        }

        @Override
        public boolean canSeeFriendlyInvisibles() {
            return false;
        }

        @Override
        public String formatText(String text) {
            return text != null ? text : "";
        }
    }
}
