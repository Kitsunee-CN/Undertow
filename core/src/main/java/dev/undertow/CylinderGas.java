package dev.undertow;

/** Shared physical capacity and four-segment gauge. Never round the stored amount. */
final class CylinderGas {
    static final float CAPACITY = Dive.CAPACITY / 2;

    static float bounded(float gas) {
        return Float.isFinite(gas) ? Math.max(0, Math.min(gas, CAPACITY)) : 0;
    }

    static int level(float gas) {
        return (int)Math.ceil(4 * bounded(gas) / CAPACITY);
    }
}
