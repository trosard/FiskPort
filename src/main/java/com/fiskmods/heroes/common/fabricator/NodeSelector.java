package com.fiskmods.heroes.common.fabricator;

import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 1:1 server-safe port of 1.7.10 {@code com.fiskmods.heroes.common.predicate.NodeSelector}.
 * Supports full-name substring matching, hero version matching, and {@code @domain} filtering.
 */
public final class NodeSelector {
    public static final Pattern DOMAIN_PATTERN = Pattern.compile("(?<=^| )@(\\w+)(?=$| )");

    private NodeSelector() {}

    public static boolean matches(FabricatorNode node, String query) {
        if (node == null) return false;
        if (query == null || query.isEmpty()) return true;
        String s = query.trim().replaceAll(" {2,}", " ").toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return true;

        if (node.getLocalizedName().toLowerCase(Locale.ROOT).contains(s)) {
            return true;
        }
        Hero hero = node.getSuit();
        if (hero != null) {
            return matches(hero, s);
        }
        ResourceLocation id = ResourceLocation.tryParse(node.id);
        String domain = id != null ? id.getNamespace() : "fiskheroes";
        String remaining = matchDomain(domain, s);
        if (remaining == null) {
            return false;
        }
        return remaining.isEmpty() || node.getLocalizedName().toLowerCase(Locale.ROOT).contains(remaining);
    }

    public static boolean matches(Hero hero, String query) {
        if (hero == null) return false;
        if (query == null || query.isEmpty()) return true;
        String s = query.trim().replaceAll(" {2,}", " ").toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return true;

        String remaining = matchDomain(hero.getDomain(), s);
        if (remaining == null) {
            return false;
        }
        if (remaining.isEmpty()) {
            return true;
        }
        String formatted = HeroIteration.formatHero(hero.getDefault()).toLowerCase(Locale.ROOT);
        if (formatted.contains(remaining)) {
            return true;
        }
        String rawName = Component.translatable(hero.getLocalizedName()).getString().toLowerCase(Locale.ROOT);
        if (rawName.contains(remaining)) {
            return true;
        }
        if (hero.getVersion() != null && !hero.getVersion().isEmpty()) {
            String ver = Component.translatable(hero.getVersion()).getString().toLowerCase(Locale.ROOT);
            if (ver.contains(remaining)) {
                return true;
            }
        }
        return hero.getName().toLowerCase(Locale.ROOT).contains(remaining);
    }

    public static String matchDomain(String domain, String s) {
        Matcher m = DOMAIN_PATTERN.matcher(s);
        if (m.find()) {
            String match = s.substring(m.start() + 1, m.end());
            if (!domain.toLowerCase(Locale.ROOT).startsWith(match)) {
                return null;
            }
            s = (s.substring(0, m.start()) + s.substring(m.end())).trim().replaceAll(" {2,}", " ");
        }
        return s;
    }
}
