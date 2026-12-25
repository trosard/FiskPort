package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.common.hero.AttributeProfile;

public class JSAttributeProfile {
    private final AttributeProfile profile;

    private JSAttributeProfile(AttributeProfile profile) {
        this.profile = profile;
    }

    public static JSAttributeProfile wrap(AttributeProfile profile) {
        return new JSAttributeProfile(profile);
    }

    public void addAttribute(String key, double value, int operator) {
        profile.addAttribute(key, value, operator);
    }

    public void inheritDefaults() {
        profile.inheritDefaults();
    }

    public void revokeAugments() {
        profile.revokeAugments();
    }
}
