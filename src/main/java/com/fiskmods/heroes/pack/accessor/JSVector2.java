package com.fiskmods.heroes.pack.accessor;

import java.util.Locale;
import java.util.Objects;

public class JSVector2 {
    public static final JSVector2 ZERO = new JSVector2(0.0, 0.0);
    private final double xCoord;
    private final double yCoord;

    private JSVector2(double x, double y) {
        this.xCoord = x;
        this.yCoord = y;
    }

    public static JSVector2 wrap(double x, double y) {
        return new JSVector2(x, y);
    }

    public double x() { return xCoord; }
    public double y() { return yCoord; }

    public boolean equals(double x, double y) {
        return this.xCoord == x && this.yCoord == y;
    }

    public boolean equals(JSVector2 vector) {
        return vector != null && equals(vector.xCoord, vector.yCoord);
    }

    public JSVector2 add(double x, double y) {
        return new JSVector2(this.xCoord + x, this.yCoord + y);
    }

    public JSVector2 add(JSVector2 vector) {
        return vector != null ? add(vector.xCoord, vector.yCoord) : this;
    }

    public JSVector2 multiply(double x, double y) {
        return new JSVector2(this.xCoord * x, this.yCoord * y);
    }

    public JSVector2 multiply(double factor) {
        return multiply(factor, factor);
    }

    public JSVector2 multiply(JSVector2 vector) {
        return vector != null ? multiply(vector.xCoord, vector.yCoord) : ZERO;
    }

    public double squareDistanceTo(double x, double y) {
        double dx = x - this.xCoord;
        double dy = y - this.yCoord;
        return dx * dx + dy * dy;
    }

    public double squareDistanceTo(JSVector2 vector) {
        return vector != null ? squareDistanceTo(vector.xCoord, vector.yCoord) : squareDistanceTo(0.0, 0.0);
    }

    public double distanceTo(double x, double y) {
        return Math.sqrt(squareDistanceTo(x, y));
    }

    public double distanceTo(JSVector2 vector) {
        return vector != null ? distanceTo(vector.xCoord, vector.yCoord) : length();
    }

    public double angleTo(double x, double y) {
        return Math.atan2(y - this.yCoord, x - this.xCoord) * 180.0 / Math.PI;
    }

    public double angleTo(JSVector2 vector) {
        return vector != null ? angleTo(vector.xCoord, vector.yCoord) : angleTo(0.0, 0.0);
    }

    public double length() { return Math.sqrt(xCoord * xCoord + yCoord * yCoord); }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        return obj instanceof JSVector2 other && equals(other.xCoord, other.yCoord);
    }

    @Override
    public int hashCode() {
        return Objects.hash(xCoord, yCoord);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "(%s, %s)", xCoord, yCoord);
    }
}
