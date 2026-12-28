package com.fiskmods.heroes.pack.accessor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.Objects;

public class JSVector3 {
    public static final JSVector3 ZERO = new JSVector3(0.0, 0.0, 0.0);
    private final double xCoord;
    private final double yCoord;
    private final double zCoord;

    private JSVector3(double x, double y, double z) {
        this.xCoord = x;
        this.yCoord = y;
        this.zCoord = z;
    }

    public static JSVector3 wrap(double x, double y, double z) {
        return new JSVector3(x, y, z);
    }

    public static JSVector3 wrap(Vec3 v) {
        return v != null ? new JSVector3(v.x, v.y, v.z) : ZERO;
    }

    public double x() { return xCoord; }
    public double y() { return yCoord; }
    public double z() { return zCoord; }

    public boolean equals(double x, double y, double z) {
        return this.xCoord == x && this.yCoord == y && this.zCoord == z;
    }

    public boolean equals(JSVector3 v) {
        return v != null && equals(v.xCoord, v.yCoord, v.zCoord);
    }

    public JSVector2 xy() { return JSVector2.wrap(xCoord, yCoord); }
    public JSVector2 xz() { return JSVector2.wrap(xCoord, zCoord); }
    public JSVector2 yx() { return JSVector2.wrap(yCoord, xCoord); }
    public JSVector2 yz() { return JSVector2.wrap(yCoord, zCoord); }
    public JSVector2 zx() { return JSVector2.wrap(zCoord, xCoord); }
    public JSVector2 zy() { return JSVector2.wrap(zCoord, yCoord); }

    public JSVector3 add(double x, double y, double z) { return new JSVector3(xCoord + x, yCoord + y, zCoord + z); }
    public JSVector3 add(JSVector3 v) { return add(v.xCoord, v.yCoord, v.zCoord); }
    public JSVector3 subtract(double x, double y, double z) { return new JSVector3(xCoord - x, yCoord - y, zCoord - z); }
    public JSVector3 subtract(JSVector3 v) { return subtract(v.xCoord, v.yCoord, v.zCoord); }
    public JSVector3 multiply(double x, double y, double z) { return new JSVector3(xCoord * x, yCoord * y, zCoord * z); }
    public JSVector3 multiply(double factor) { return multiply(factor, factor, factor); }
    public JSVector3 multiply(JSVector3 v) { return multiply(v.xCoord, v.yCoord, v.zCoord); }

    public double dot(JSVector3 v) { return xCoord * v.xCoord + yCoord * v.yCoord + zCoord * v.zCoord; }

    public JSVector3 normalized() {
        double len = length();
        return len < 1.0E-4 ? ZERO : new JSVector3(xCoord / len, yCoord / len, zCoord / len);
    }

    public double squareDistanceTo(double x, double y, double z) {
        double dx = x - xCoord, dy = y - yCoord, dz = z - zCoord;
        return dx * dx + dy * dy + dz * dz;
    }

    public double squareDistanceTo(JSVector3 v) { return squareDistanceTo(v.xCoord, v.yCoord, v.zCoord); }
    public double distanceTo(double x, double y, double z) { return Math.sqrt(squareDistanceTo(x, y, z)); }
    public double distanceTo(JSVector3 v) { return distanceTo(v.xCoord, v.yCoord, v.zCoord); }
    public double length() { return Math.sqrt(xCoord * xCoord + yCoord * yCoord + zCoord * zCoord); }

    int[] toIntArray() {
        return new int[]{Mth.floor(xCoord), Mth.floor(yCoord), Mth.floor(zCoord)};
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        return obj instanceof JSVector3 other && equals(other.xCoord, other.yCoord, other.zCoord);
    }

    @Override
    public int hashCode() {
        return Objects.hash(xCoord, yCoord, zCoord);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "(%s, %s, %s)", xCoord, yCoord, zCoord);
    }
}
