package com.fiskmods.heroes.pack.accessor;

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
    public double length() { return Math.sqrt(xCoord * xCoord + yCoord * yCoord); }
}
