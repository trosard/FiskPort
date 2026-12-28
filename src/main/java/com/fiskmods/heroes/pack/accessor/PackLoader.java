package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.util.thread.EffectiveSide;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public enum PackLoader {
    INSTANCE;

    private static final ConcurrentHashMap<String, Short> NAME_TO_ID = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Short, String> ID_TO_NAME = new ConcurrentHashMap<>();
    private static volatile boolean clientChatReflectionInit = false;
    private static volatile Method mcGetInstanceMethod = null;
    private static volatile Field mcPlayerField = null;

    public final Map<String, Object> globals = Collections.synchronizedMap(new HashMap<>());

    public boolean isPackLoaded(String domain) {
        if (domain == null || domain.isEmpty()) return false;
        String norm = domain.trim().toLowerCase(Locale.ROOT);
        for (String d : HeroPackResourceIndex.INSTANCE.getAllDomains()) {
            if (d.equalsIgnoreCase(norm)) return true;
        }
        return false;
    }

    public List<String> getLoadedPacks() {
        return new ArrayList<>(HeroPackResourceIndex.INSTANCE.getAllDomains());
    }

    public void print(Object obj) {
        FiskHeroes.LOGGER.info("[HeroPack] {}", obj);
    }

    public void printChat(Object obj) {
        String msg = String.valueOf(obj);
        FiskHeroes.LOGGER.info("[HeroPack/Chat] {}", msg);
        try {
            if (FMLEnvironment.dist.isClient()) {
                displayClientChatSafe(msg);
            }
        } catch (Throwable ignored) {
            // Headless environment without FML dist
        }
    }

    private static void displayClientChatSafe(String msg) {
        if (!clientChatReflectionInit) {
            try {
                Class<?> mcClass = Class.forName("net.minecraft.client.Minecraft");
                mcGetInstanceMethod = mcClass.getMethod("getInstance");
                mcPlayerField = mcClass.getField("player");
            } catch (Throwable ignored) {
                mcGetInstanceMethod = null;
                mcPlayerField = null;
            }
            clientChatReflectionInit = true;
        }
        Method getInst = mcGetInstanceMethod;
        Field playerField = mcPlayerField;
        if (getInst == null || playerField == null) return;
        try {
            Object mc = getInst.invoke(null);
            if (mc == null) return;
            Object playerObj = playerField.get(mc);
            if (playerObj instanceof Player player) {
                player.displayClientMessage(Component.literal(msg), false);
            }
        } catch (Throwable ignored) {
            // Not in-world or client unavailable
        }
    }

    public String getSide() {
        try {
            return EffectiveSide.get().name();
        } catch (Throwable ignored) {
            return Thread.currentThread().getName().toLowerCase(Locale.ROOT).contains("server") ? "SERVER" : "CLIENT";
        }
    }

    public JSVector3 asVec3(double x, double y, double z) {
        return JSVector3.wrap(x, y, z);
    }

    public JSVector2 asVec2(double x, double y) {
        return JSVector2.wrap(x, y);
    }

    public int getNumericalItemId(String name) {
        if (name == null || name.isEmpty()) return 0;
        String norm = FiskHeroes.namespace(name.trim().toLowerCase(Locale.ROOT));
        String lookup = "fisktag:weapon".equals(norm) ? "fiskheroes:fisktag_weapon" : norm;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(lookup);
            if (rl != null) {
                Item item = BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
                if (item != null && item != Items.AIR) {
                    int id = Item.getId(item);
                    if (id > 0) {
                        short sid = (short) id;
                        NAME_TO_ID.put(norm, sid);
                        ID_TO_NAME.put(sid, lookup);
                        return id;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Headless unit test without Minecraft bootstrap: fall through to deterministic positive short hash
        }
        short fallback = (short) ((norm.hashCode() & 0x3FFF) + 4096);
        NAME_TO_ID.put(norm, fallback);
        ID_TO_NAME.putIfAbsent(fallback, norm);
        return fallback & 0xFFFF;
    }

    public static String getItemIdFromNumerical(short numId) {
        if (numId == 0) return null;
        String cached = ID_TO_NAME.get(numId);
        if (cached != null) return cached;
        int id = numId & 0xFFFF;
        if (id > 0) {
            try {
                Item item = Item.byId(id);
                if (item != null && item != Items.AIR) {
                    ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
                    if (key != null) {
                        String str = key.toString();
                        ID_TO_NAME.put(numId, str);
                        NAME_TO_ID.putIfAbsent(str, numId);
                        return str;
                    }
                }
            } catch (Throwable ignored) {
                // Headless unit test without Minecraft bootstrap
            }
        }
        return null;
    }
}
