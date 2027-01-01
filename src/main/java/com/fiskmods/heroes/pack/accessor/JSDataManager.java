package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.Unbreakable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public enum JSDataManager {
    INSTANCE;

    /**
     * Nashorn-friendly replacement for 1.7.10 NBTTagCompound.
     * Supports both standalone in-memory tags (for dynamic dataVars) AND live {@link ItemStack}
     * {@link DataComponents#CUSTOM_DATA} backing (exposing {@code "HeroType"} for hero armor items).
     */
    public static class JSCompoundTag {
        public final Map<String, Object> map = new LinkedHashMap<>();
        private final ItemStack backingStack;
        private CompoundTag backingTag;
        private JSCompoundTag parentRoot;

        public JSCompoundTag() {
            this.backingStack = null;
            this.backingTag = null;
            this.parentRoot = null;
        }

        public JSCompoundTag(CompoundTag backingTag, ItemStack backingStack, JSCompoundTag parentRoot) {
            this.backingStack = backingStack;
            this.backingTag = backingTag;
            this.parentRoot = parentRoot;
        }

        public static JSCompoundTag forItemStack(ItemStack stack) {
            if (stack == null || stack.isEmpty()) {
                return new JSCompoundTag();
            }
            CustomData custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
            CompoundTag copy = custom.copyTag();
            // Expose legacy 1.7.10 "HeroType" string for ItemHeroArmor suits
            ModDataComponents.HeroSuitComponent suit = stack.get(ModDataComponents.HERO_SUIT.get());
            if (suit != null && suit.heroType() != null && !suit.heroType().isEmpty() && !copy.contains("HeroType")) {
                copy.putString("HeroType", suit.heroType());
            }
            if (Boolean.TRUE.equals(stack.get(ModDataComponents.DUAL_WIELD.get())) && !copy.contains("Dual")) {
                copy.putByte("Dual", (byte) 1);
            }
            if (Boolean.TRUE.equals(stack.get(ModDataComponents.ELECTROMAGNETIC.get())) && !copy.contains("Electromagnetic")) {
                copy.putByte("Electromagnetic", (byte) 1);
            }
            String storedHero = stack.get(ModDataComponents.STORED_HERO.get());
            if (storedHero != null && !storedHero.isEmpty() && !copy.contains("Suit")) {
                copy.putString("Suit", storedHero);
            }
            if (stack.has(DataComponents.UNBREAKABLE) && !copy.contains("Unbreakable")) {
                copy.putByte("Unbreakable", (byte) 1);
            }
            return new JSCompoundTag(copy, stack, null);
        }

        private void flush() {
            if (parentRoot != null) {
                parentRoot.flush();
            } else if (backingStack != null && !backingStack.isEmpty() && backingTag != null) {
                backingStack.set(DataComponents.CUSTOM_DATA, CustomData.of(backingTag.copy()));
                if (backingTag.contains("Unbreakable", Tag.TAG_ANY_NUMERIC)) {
                    if (backingTag.getBoolean("Unbreakable")) {
                        if (!backingStack.has(DataComponents.UNBREAKABLE)) {
                            backingStack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
                        }
                    } else {
                        backingStack.remove(DataComponents.UNBREAKABLE);
                    }
                }
                if (backingStack.getItem() instanceof ItemHeroArmor && backingTag.contains("HeroType", Tag.TAG_STRING)) {
                    String newHeroType = backingTag.getString("HeroType");
                    ModDataComponents.HeroSuitComponent cur = backingStack.get(ModDataComponents.HERO_SUIT.get());
                    if (newHeroType != null && !newHeroType.isEmpty() && (cur == null || !newHeroType.equals(cur.heroType()))) {
                        ModDataComponents.HeroSuitComponent updated = cur != null
                                ? cur.withHeroType(newHeroType)
                                : new ModDataComponents.HeroSuitComponent(newHeroType, 0, false, 0);
                        backingStack.set(ModDataComponents.HERO_SUIT.get(), updated);
                    }
                }
            }
        }

        private JSCompoundTag rootForChildren() {
            return parentRoot != null ? parentRoot : (backingStack != null ? this : null);
        }

        private CompoundTag unwrapOrCreateChild(String key) {
            if (backingTag == null) return null;
            if (backingTag.contains(key, Tag.TAG_COMPOUND)) {
                return backingTag.getCompound(key);
            }
            CompoundTag child = new CompoundTag();
            backingTag.put(key, child);
            return child;
        }

        public void setBoolean(String key, boolean val) {
            if (backingTag != null) {
                backingTag.putBoolean(key, val);
                flush();
            } else {
                map.put(key, val);
            }
        }

        public void setByte(String key, int val) {
            if (backingTag != null) {
                backingTag.putByte(key, (byte) val);
                flush();
            } else {
                map.put(key, (byte) val);
            }
        }

        public void setShort(String key, int val) {
            if (backingTag != null) {
                backingTag.putShort(key, (short) val);
                flush();
            } else {
                map.put(key, (short) val);
            }
        }

        public void setInteger(String key, int val) {
            if (backingTag != null) {
                backingTag.putInt(key, val);
                flush();
            } else {
                map.put(key, val);
            }
        }

        public void setLong(String key, long val) {
            if (backingTag != null) {
                backingTag.putLong(key, val);
                flush();
            } else {
                map.put(key, val);
            }
        }

        public void setByteArray(String key, Object val) {
            byte[] arr = toByteArray(val);
            if (backingTag != null) {
                backingTag.putByteArray(key, arr);
                flush();
            } else {
                map.put(key, arr);
            }
        }

        public void setIntArray(String key, Object val) {
            int[] arr = toIntArray(val);
            if (backingTag != null) {
                backingTag.putIntArray(key, arr);
                flush();
            } else {
                map.put(key, arr);
            }
        }

        public void setFloat(String key, double val) {
            if (backingTag != null) {
                backingTag.putFloat(key, (float) val);
                flush();
            } else {
                map.put(key, (float) val);
            }
        }

        public void setDouble(String key, double val) {
            if (backingTag != null) {
                backingTag.putDouble(key, val);
                flush();
            } else {
                map.put(key, val);
            }
        }

        public void setString(String key, Object val) {
            String s = val != null ? String.valueOf(val) : "";
            if (backingTag != null) {
                backingTag.putString(key, s);
                flush();
            } else {
                map.put(key, s);
            }
        }

        public void setCompoundTag(String key, Object val) {
            if (backingTag != null) {
                if (val instanceof JSCompoundTag t) {
                    CompoundTag child = t.toCompoundTag();
                    backingTag.put(key, child);
                    if (t.backingTag == null && t.backingStack == null) {
                        t.backingTag = child;
                        t.parentRoot = rootForChildren();
                    }
                } else if (val instanceof CompoundTag ct) {
                    backingTag.put(key, ct.copy());
                }
                flush();
            } else {
                map.put(key, val);
            }
        }

        public void setTagList(String key, Object val) {
            if (backingTag != null) {
                if (val instanceof JSTagList l) {
                    ListTag lt = l.toListTag();
                    backingTag.put(key, lt);
                    if (l.backingList == null) {
                        l.backingList = lt;
                        l.parentRoot = rootForChildren();
                    }
                } else if (val instanceof ListTag lt) {
                    backingTag.put(key, lt.copy());
                }
                flush();
            } else {
                map.put(key, val);
            }
        }

        public void setTag(String key, Object val) {
            if (val instanceof Boolean b) setBoolean(key, b);
            else if (val instanceof Byte b) setByte(key, b);
            else if (val instanceof Short s) setShort(key, s);
            else if (val instanceof Integer i) setInteger(key, i);
            else if (val instanceof Long l) setLong(key, l);
            else if (val instanceof Float f) setFloat(key, f);
            else if (val instanceof Double d) setDouble(key, d);
            else if (val instanceof byte[] ba) setByteArray(key, ba);
            else if (val instanceof int[] ia) setIntArray(key, ia);
            else if (val instanceof String s) setString(key, s);
            else if (val instanceof JSCompoundTag || val instanceof CompoundTag) setCompoundTag(key, val);
            else if (val instanceof JSTagList || val instanceof ListTag) setTagList(key, val);
            else map.put(key, val);
        }

        public void removeTag(String key) {
            if (backingTag != null) {
                backingTag.remove(key);
                flush();
            } else {
                map.remove(key);
            }
        }

        public boolean hasKey(String key) {
            if (backingTag != null) return backingTag.contains(key);
            return map.containsKey(key);
        }

        public boolean getBoolean(String key) {
            if (backingTag != null) return backingTag.getBoolean(key);
            return map.get(key) instanceof Boolean b && b;
        }

        public byte getByte(String key) {
            if (backingTag != null) return backingTag.getByte(key);
            return map.get(key) instanceof Number n ? n.byteValue() : 0;
        }

        public short getShort(String key) {
            if (backingTag != null) return backingTag.getShort(key);
            return map.get(key) instanceof Number n ? n.shortValue() : 0;
        }

        public int getInteger(String key) {
            if (backingTag != null) return backingTag.getInt(key);
            return map.get(key) instanceof Number n ? n.intValue() : 0;
        }

        public long getLong(String key) {
            if (backingTag != null) return backingTag.getLong(key);
            return map.get(key) instanceof Number n ? n.longValue() : 0L;
        }

        public byte[] getByteArray(String key) {
            if (backingTag != null) return backingTag.getByteArray(key);
            return map.get(key) instanceof byte[] ba ? ba : new byte[0];
        }

        public int[] getIntArray(String key) {
            if (backingTag != null) return backingTag.getIntArray(key);
            return map.get(key) instanceof int[] ia ? ia : new int[0];
        }

        public float getFloat(String key) {
            if (backingTag != null) return backingTag.getFloat(key);
            return map.get(key) instanceof Number n ? n.floatValue() : 0.0F;
        }

        public double getDouble(String key) {
            if (backingTag != null) return backingTag.getDouble(key);
            return map.get(key) instanceof Number n ? n.doubleValue() : 0.0;
        }

        public String getString(String key) {
            if (backingTag != null) return backingTag.getString(key);
            Object v = map.get(key);
            return v != null ? String.valueOf(v) : "";
        }

        public JSCompoundTag getCompoundTag(String key) {
            if (backingTag != null) {
                if (backingTag.contains(key, Tag.TAG_COMPOUND)) {
                    return new JSCompoundTag(backingTag.getCompound(key), null, rootForChildren());
                }
                return new JSCompoundTag();
            }
            return map.get(key) instanceof JSCompoundTag t ? t : new JSCompoundTag();
        }

        public JSTagList getTagList(String key) {
            if (backingTag != null) {
                if (backingTag.contains(key, Tag.TAG_LIST)) {
                    Tag raw = backingTag.get(key);
                    if (raw instanceof ListTag lt) {
                        return JSTagList.fromListTag(lt, rootForChildren());
                    }
                }
                return new JSTagList();
            }
            return map.get(key) instanceof JSTagList l ? l : new JSTagList();
        }

        public JSTagList getStringList(String key) {
            if (backingTag != null) {
                if (backingTag.contains(key, Tag.TAG_LIST)) {
                    ListTag lt = backingTag.getList(key, Tag.TAG_STRING);
                    JSTagList out = new JSTagList();
                    for (int i = 0; i < lt.size(); i++) {
                        out.appendString(lt.getString(i));
                    }
                    return out;
                }
                return new JSTagList();
            }
            return map.get(key) instanceof JSTagList l ? l : new JSTagList();
        }

        public JSTagList getDoubleList(String key) {
            if (backingTag != null) {
                if (backingTag.contains(key, Tag.TAG_LIST)) {
                    ListTag lt = backingTag.getList(key, Tag.TAG_DOUBLE);
                    JSTagList out = new JSTagList();
                    for (int i = 0; i < lt.size(); i++) {
                        out.appendDouble(lt.getDouble(i));
                    }
                    return out;
                }
                return new JSTagList();
            }
            return map.get(key) instanceof JSTagList l ? l : new JSTagList();
        }

        public JSTagList getFloatList(String key) {
            if (backingTag != null) {
                if (backingTag.contains(key, Tag.TAG_LIST)) {
                    ListTag lt = backingTag.getList(key, Tag.TAG_FLOAT);
                    JSTagList out = new JSTagList();
                    for (int i = 0; i < lt.size(); i++) {
                        out.appendFloat(lt.getFloat(i));
                    }
                    return out;
                }
                return new JSTagList();
            }
            return map.get(key) instanceof JSTagList l ? l : new JSTagList();
        }

        public JSTagList getIntArrayList(String key) {
            if (backingTag != null) {
                if (backingTag.contains(key, Tag.TAG_LIST)) {
                    ListTag lt = backingTag.getList(key, Tag.TAG_INT_ARRAY);
                    JSTagList out = new JSTagList();
                    for (int i = 0; i < lt.size(); i++) {
                        out.appendIntArray(lt.getIntArray(i));
                    }
                    return out;
                }
                return new JSTagList();
            }
            return map.get(key) instanceof JSTagList l ? l : new JSTagList();
        }

        public Object get(String key) {
            if (backingTag != null) return backingTag.get(key);
            return map.get(key);
        }

        public boolean isEmpty() {
            return backingTag != null ? backingTag.isEmpty() : map.isEmpty();
        }

        public CompoundTag toCompoundTag() {
            if (backingTag != null) return backingTag.copy();
            CompoundTag ct = new CompoundTag();
            for (Map.Entry<String, Object> e : map.entrySet()) {
                Object v = e.getValue();
                if (v instanceof Boolean b) ct.putBoolean(e.getKey(), b);
                else if (v instanceof Byte b) ct.putByte(e.getKey(), b);
                else if (v instanceof Short s) ct.putShort(e.getKey(), s);
                else if (v instanceof Integer i) ct.putInt(e.getKey(), i);
                else if (v instanceof Long l) ct.putLong(e.getKey(), l);
                else if (v instanceof Float f) ct.putFloat(e.getKey(), f);
                else if (v instanceof Double d) ct.putDouble(e.getKey(), d);
                else if (v instanceof byte[] ba) ct.putByteArray(e.getKey(), ba);
                else if (v instanceof int[] ia) ct.putIntArray(e.getKey(), ia.clone());
                else if (v instanceof String s) ct.putString(e.getKey(), s);
                else if (v instanceof JSCompoundTag t) ct.put(e.getKey(), t.toCompoundTag());
                else if (v instanceof JSTagList l) ct.put(e.getKey(), l.toListTag());
            }
            return ct;
        }
    }

    /**
     * Nashorn-friendly replacement for 1.7.10 NBTTagList used by HeroPack dynamic dataVars and item NBT.
     */
    public static class JSTagList {
        public final List<Object> list = new ArrayList<>();
        private ListTag backingList;
        private JSCompoundTag parentRoot;

        public JSTagList() {
            this.backingList = null;
            this.parentRoot = null;
        }

        private JSTagList(ListTag backingList, JSCompoundTag parentRoot) {
            this.backingList = backingList;
            this.parentRoot = parentRoot;
        }

        public static JSTagList fromListTag(ListTag lt, JSCompoundTag parentRoot) {
            JSTagList out = new JSTagList(lt, parentRoot);
            for (int i = 0; i < lt.size(); i++) {
                Tag el = lt.get(i);
                if (el instanceof CompoundTag ct) {
                    out.list.add(new JSCompoundTag(ct, null, parentRoot));
                } else if (el instanceof StringTag st) {
                    out.list.add(st.getAsString());
                } else if (el instanceof IntTag it) {
                    out.list.add(it.getAsInt());
                } else if (el instanceof LongTag lgt) {
                    out.list.add(lgt.getAsLong());
                } else if (el instanceof ShortTag sht) {
                    out.list.add(sht.getAsShort());
                } else if (el instanceof ByteTag bt) {
                    out.list.add(bt.getAsByte());
                } else if (el instanceof DoubleTag dt) {
                    out.list.add(dt.getAsDouble());
                } else if (el instanceof FloatTag ft) {
                    out.list.add(ft.getAsFloat());
                } else if (el instanceof IntArrayTag ia) {
                    out.list.add(ia.getAsIntArray());
                } else {
                    out.list.add(el.getAsString());
                }
            }
            return out;
        }

        private static Tag toTagElement(Object tag) {
            if (tag instanceof JSCompoundTag t) return t.toCompoundTag();
            if (tag instanceof CompoundTag ct) return ct.copy();
            if (tag instanceof Integer i) return IntTag.valueOf(i);
            if (tag instanceof Long l) return LongTag.valueOf(l);
            if (tag instanceof Short s) return ShortTag.valueOf(s);
            if (tag instanceof Byte b) return ByteTag.valueOf(b);
            if (tag instanceof Double d) return DoubleTag.valueOf(d);
            if (tag instanceof Float f) return FloatTag.valueOf(f);
            if (tag instanceof int[] ia) return new IntArrayTag(ia.clone());
            if (tag instanceof Tag nbt) return nbt.copy();
            return StringTag.valueOf(String.valueOf(tag));
        }

        private static String typeNameForTagId(int id) {
            return switch (id) {
                case Tag.TAG_BYTE -> "BYTE";
                case Tag.TAG_SHORT -> "SHORT";
                case Tag.TAG_INT -> "INT";
                case Tag.TAG_LONG -> "LONG";
                case Tag.TAG_FLOAT -> "FLOAT";
                case Tag.TAG_DOUBLE -> "DOUBLE";
                case Tag.TAG_STRING -> "STRING";
                case Tag.TAG_COMPOUND -> "COMPOUND";
                case Tag.TAG_INT_ARRAY -> "INT_ARRAY";
                default -> "EMPTY";
            };
        }

        public String type() {
            if (backingList != null && backingList.getElementType() != 0) {
                return typeNameForTagId(backingList.getElementType());
            }
            if (list.isEmpty()) {
                return "EMPTY";
            }
            Object first = list.get(0);
            if (first instanceof Byte || first instanceof ByteTag) return "BYTE";
            if (first instanceof Short || first instanceof ShortTag) return "SHORT";
            if (first instanceof Integer || first instanceof IntTag) return "INT";
            if (first instanceof Long || first instanceof LongTag) return "LONG";
            if (first instanceof Float || first instanceof FloatTag) return "FLOAT";
            if (first instanceof Double || first instanceof DoubleTag) return "DOUBLE";
            if (first instanceof String || first instanceof StringTag) return "STRING";
            if (first instanceof JSCompoundTag || first instanceof CompoundTag) return "COMPOUND";
            if (first instanceof int[] || first instanceof IntArrayTag) return "INT_ARRAY";
            return "EMPTY";
        }

        public void appendTag(Object tag) {
            if (tag != null) {
                list.add(tag);
                if (backingList != null) {
                    backingList.add(toTagElement(tag));
                    if (parentRoot != null) parentRoot.flush();
                }
            }
        }

        public void appendString(Object val) {
            String s = val != null ? String.valueOf(val) : "";
            list.add(s);
            if (backingList != null) {
                backingList.add(StringTag.valueOf(s));
                if (parentRoot != null) parentRoot.flush();
            }
        }

        public void appendFloat(double val) {
            float f = (float) val;
            list.add(f);
            if (backingList != null) {
                backingList.add(FloatTag.valueOf(f));
                if (parentRoot != null) parentRoot.flush();
            }
        }

        public void appendDouble(double val) {
            list.add(val);
            if (backingList != null) {
                backingList.add(DoubleTag.valueOf(val));
                if (parentRoot != null) parentRoot.flush();
            }
        }

        public void appendIntArray(Object val) {
            int[] arr = toIntArray(val);
            list.add(arr);
            if (backingList != null) {
                backingList.add(new IntArrayTag(arr.clone()));
                if (parentRoot != null) parentRoot.flush();
            }
        }

        public void removeTag(int index) {
            if (index >= 0 && index < list.size()) {
                list.remove(index);
                if (backingList != null && index < backingList.size()) {
                    backingList.remove(index);
                    if (parentRoot != null) parentRoot.flush();
                }
            }
        }

        public int tagCount() { return list.size(); }
        public int size() { return list.size(); }

        public JSCompoundTag getCompoundTag(int i) {
            return getCompoundTagAt(i);
        }

        public JSCompoundTag getCompoundTagAt(int i) {
            if (i >= 0 && i < list.size() && list.get(i) instanceof JSCompoundTag t) return t;
            return new JSCompoundTag();
        }

        public String getString(Object index) {
            int i = -1;
            if (index instanceof Number n) {
                i = n.intValue();
            } else if (index != null) {
                try {
                    i = Integer.parseInt(String.valueOf(index).trim());
                } catch (NumberFormatException ignored) {}
            }
            return getStringTagAt(i);
        }

        public String getStringTagAt(int i) {
            if (i >= 0 && i < list.size() && list.get(i) != null) return String.valueOf(list.get(i));
            return "";
        }

        public double getDouble(int i) {
            if (i >= 0 && i < list.size()) {
                Object o = list.get(i);
                if (o instanceof Number n) return n.doubleValue();
                if (o instanceof DoubleTag dt) return dt.getAsDouble();
                if (o instanceof FloatTag ft) return ft.getAsDouble();
                if (o != null) {
                    try {
                        return Double.parseDouble(String.valueOf(o).trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return 0.0;
        }

        public float getFloat(int i) {
            if (i >= 0 && i < list.size()) {
                Object o = list.get(i);
                if (o instanceof Number n) return n.floatValue();
                if (o instanceof FloatTag ft) return ft.getAsFloat();
                if (o instanceof DoubleTag dt) return dt.getAsFloat();
                if (o != null) {
                    try {
                        return Float.parseFloat(String.valueOf(o).trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return 0.0F;
        }

        public int[] getIntArray(int i) {
            if (i >= 0 && i < list.size()) {
                Object o = list.get(i);
                if (o instanceof int[] ia) return ia;
                if (o instanceof IntArrayTag iaTag) return iaTag.getAsIntArray();
            }
            return new int[0];
        }

        public Object get(int i) { return (i >= 0 && i < list.size()) ? list.get(i) : null; }
        public boolean isEmpty() { return list.isEmpty(); }

        public ListTag toListTag() {
            ListTag lt = new ListTag();
            for (Object o : list) {
                if (o != null) {
                    lt.add(toTagElement(o));
                }
            }
            return lt;
        }
    }

    /**
     * Lightweight Nashorn-friendly replacement for 1.7.10 DimensionalCoords.
     */
    public static class JSCoords {
        public final int posX;
        public final int posY;
        public final int posZ;
        public final int dimension;

        public JSCoords(int x, int y, int z, int dimension) {
            this.posX = x;
            this.posY = y;
            this.posZ = z;
            this.dimension = dimension;
        }

        public int x() { return posX; }
        public int y() { return posY; }
        public int z() { return posZ; }
        public int xCoord() { return posX; }
        public int yCoord() { return posY; }
        public int zCoord() { return posZ; }
        public int posX() { return posX; }
        public int posY() { return posY; }
        public int posZ() { return posZ; }
        public int dimension() { return dimension; }
        public boolean isZero() { return posX == 0 && posY == 0 && posZ == 0 && dimension == 0; }
        public int[] toArray() { return new int[]{posX, posY, posZ}; }
    }

    public void setData(JSEntity jsEntity, String key, Object value) {
        Entity e = jsEntity != null ? jsEntity.unwrap() : null;
        if (e == null) return;
        e.getData(ModAttachments.HERO_DATA).set(key, value);
    }

    public void setDataWithNotify(JSEntity jsEntity, String key, Object value) {
        Entity e = jsEntity != null ? jsEntity.unwrap() : null;
        if (e == null) return;
        HeroEntityData data = e.getData(ModAttachments.HERO_DATA);
        data.set(key, value);
        data.markDirty();
    }

    public void setInterpolatedData(JSEntity jsEntity, String key, Object value) {
        Entity e = jsEntity != null ? jsEntity.unwrap() : null;
        if (e == null) return;
        e.getData(ModAttachments.HERO_DATA).setInterpolated(key, value);
    }

    public void incrementData(JSEntity jsEntity, String key, float ticksIncr, float ticksDecr, boolean incr, boolean decr) {
        Entity e = jsEntity != null ? jsEntity.unwrap() : null;
        if (e == null) return;
        e.getData(ModAttachments.HERO_DATA).incrementFloat(key, ticksIncr, ticksDecr, incr, decr);
    }

    public void incrementData(JSEntity jsEntity, String key, float ticks, boolean incr, boolean decr) {
        incrementData(jsEntity, key, ticks, ticks, incr, decr);
    }

    public void incrementData(JSEntity jsEntity, String key, float ticksIncr, float ticksDecr, boolean condition) {
        incrementData(jsEntity, key, ticksIncr, ticksDecr, condition, !condition);
    }

    public void incrementData(JSEntity jsEntity, String key, float ticks, boolean condition) {
        incrementData(jsEntity, key, ticks, ticks, condition, !condition);
    }

    // --- NBT / Coords factory & mutator methods used by external HeroPacks ---

    private static final Pattern LEGACY_LIST_INDEX_PATTERN = Pattern.compile("(?<=[\\[,])\\s*\\d+\\s*:");

    public static String normalizeLegacySnbt(String snbt) {
        if (snbt == null) return "{}";
        return LEGACY_LIST_INDEX_PATTERN.matcher(snbt.trim()).replaceAll("");
    }

    public JSCompoundTag newCompoundTag() {
        return new JSCompoundTag();
    }

    public JSCompoundTag newCompoundTag(String snbt) {
        if (snbt == null || snbt.isBlank()) return new JSCompoundTag();
        try {
            CompoundTag parsed = TagParser.parseTag(normalizeLegacySnbt(snbt));
            return new JSCompoundTag(parsed, null, null);
        } catch (Throwable ignored) {
            return new JSCompoundTag();
        }
    }

    public JSTagList newTagList() {
        return new JSTagList();
    }

    public JSTagList newTagList(String snbt) {
        if (snbt == null || snbt.isBlank()) return new JSTagList();
        try {
            String cleaned = normalizeLegacySnbt(snbt);
            CompoundTag wrapper = TagParser.parseTag("{L:" + cleaned + "}");
            if (wrapper.contains("L", Tag.TAG_LIST)) {
                Tag raw = wrapper.get("L");
                if (raw instanceof ListTag lt) {
                    return JSTagList.fromListTag(lt, null);
                }
            }
        } catch (Throwable ignored) {
        }
        return new JSTagList();
    }

    public JSCoords newCoords(double x, double y, double z) {
        return new JSCoords((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), 0);
    }

    public JSCoords newCoords(double x, double y, double z, int dim) {
        return new JSCoords((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), dim);
    }

    public void setBoolean(Object tag, String key, boolean val) {
        if (tag instanceof JSCompoundTag t) t.setBoolean(key, val);
    }

    public void setByte(Object tag, String key, int val) {
        if (tag instanceof JSCompoundTag t) t.setByte(key, val);
    }

    public void setShort(Object tag, String key, int val) {
        if (tag instanceof JSCompoundTag t) t.setShort(key, val);
    }

    private static byte[] toByteArray(Object value) {
        if (value instanceof byte[] ba) {
            return ba.clone();
        }
        if (value instanceof Collection<?> col) {
            List<Byte> bytes = new ArrayList<>();
            for (Object item : col) {
                if (item instanceof Number n) {
                    bytes.add(n.byteValue());
                }
            }
            byte[] out = new byte[bytes.size()];
            for (int i = 0; i < out.length; i++) out[i] = bytes.get(i);
            return out;
        }
        if (value instanceof Map<?, ?> m) {
            List<Byte> bytes = new ArrayList<>();
            for (Object item : m.values()) {
                if (item instanceof Number n) {
                    bytes.add(n.byteValue());
                }
            }
            byte[] out = new byte[bytes.size()];
            for (int i = 0; i < out.length; i++) out[i] = bytes.get(i);
            return out;
        }
        if (value instanceof Object[] arr) {
            List<Byte> bytes = new ArrayList<>();
            for (Object item : arr) {
                if (item instanceof Number n) {
                    bytes.add(n.byteValue());
                }
            }
            byte[] out = new byte[bytes.size()];
            for (int i = 0; i < out.length; i++) out[i] = bytes.get(i);
            return out;
        }
        return new byte[0];
    }

    private static int[] toIntArray(Object value) {
        if (value instanceof int[] ia) {
            return ia.clone();
        }
        if (value instanceof Collection<?> col) {
            List<Integer> ints = new ArrayList<>();
            for (Object item : col) {
                if (item instanceof Number n) {
                    ints.add(n.intValue());
                }
            }
            int[] out = new int[ints.size()];
            for (int i = 0; i < out.length; i++) out[i] = ints.get(i);
            return out;
        }
        if (value instanceof Map<?, ?> m) {
            List<Integer> ints = new ArrayList<>();
            for (Object item : m.values()) {
                if (item instanceof Number n) {
                    ints.add(n.intValue());
                }
            }
            int[] out = new int[ints.size()];
            for (int i = 0; i < out.length; i++) out[i] = ints.get(i);
            return out;
        }
        if (value instanceof Object[] arr) {
            List<Integer> ints = new ArrayList<>();
            for (Object item : arr) {
                if (item instanceof Number n) {
                    ints.add(n.intValue());
                }
            }
            int[] out = new int[ints.size()];
            for (int i = 0; i < out.length; i++) out[i] = ints.get(i);
            return out;
        }
        return new int[0];
    }

    public void setInteger(Object tag, String key, int val) {
        if (tag instanceof JSCompoundTag t) t.setInteger(key, val);
    }

    public void setLong(Object tag, String key, long val) {
        if (tag instanceof JSCompoundTag t) t.setLong(key, val);
    }

    public void setByteArray(Object tag, String key, Object val) {
        if (tag instanceof JSCompoundTag t) t.setByteArray(key, val);
    }

    public void setIntArray(Object tag, String key, Object val) {
        if (tag instanceof JSCompoundTag t) t.setIntArray(key, val);
    }

    public void setFloat(Object tag, String key, double val) {
        if (tag instanceof JSCompoundTag t) t.setFloat(key, val);
    }

    public void setDouble(Object tag, String key, double val) {
        if (tag instanceof JSCompoundTag t) t.setDouble(key, val);
    }

    public void setString(Object tag, String key, Object val) {
        if (tag instanceof JSCompoundTag t) t.setString(key, val);
    }

    public void setCompoundTag(Object tag, String key, Object val) {
        if (tag instanceof JSCompoundTag t) t.setCompoundTag(key, val);
    }

    public void setTagList(Object tag, String key, Object val) {
        if (tag instanceof JSCompoundTag t) t.setTagList(key, val);
    }

    public void appendTag(Object list, Object tag) {
        if (list instanceof JSTagList l) l.appendTag(tag);
    }

    public void appendString(Object list, Object val) {
        if (list instanceof JSTagList l) l.appendString(val);
    }

    public void appendFloat(Object list, double val) {
        if (list instanceof JSTagList l) l.appendFloat(val);
    }

    public void appendDouble(Object list, double val) {
        if (list instanceof JSTagList l) l.appendDouble(val);
    }

    public void appendIntArray(Object list, Object val) {
        if (list instanceof JSTagList l) l.appendIntArray(val);
    }

    public void removeTag(Object tagOrList, Object keyOrIdx) {
        if (tagOrList instanceof JSCompoundTag t && keyOrIdx != null) {
            t.removeTag(String.valueOf(keyOrIdx));
        } else if (tagOrList instanceof JSTagList l && keyOrIdx instanceof Number n) {
            l.removeTag(n.intValue());
        }
    }
}
