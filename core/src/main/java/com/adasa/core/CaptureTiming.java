package com.adasa.core;

/** Device-independent bounded capture sequencing. A timeout is a fallback,
 * not evidence that the lens is focused or the exposure has converged. */
public final class CaptureTiming {
    public static final long AF_TIMEOUT_MS=650, AE_TIMEOUT_MS=1250, METER_TIMEOUT_MS=1600, SHOT_TIMEOUT_MS=9000;
    private CaptureTiming(){}
    public static boolean fastPath(boolean fresh,boolean afReady,boolean aeReady,boolean flashOff){
        return fresh&&afReady&&aeReady&&flashOff;
    }
    public static boolean focusReady(boolean stateKnown,boolean locked,long elapsed){
        return !stateKnown||locked||elapsed>=AF_TIMEOUT_MS;
    }
    public static boolean needsPrecapture(boolean usesFlash,boolean stateKnown,boolean converged){
        return usesFlash||(stateKnown&&!converged);
    }
    public static boolean exposureReady(boolean stateKnown,boolean sawPrecapture,boolean inPrecapture,long elapsed){
        return !stateKnown||(sawPrecapture&&!inPrecapture)||elapsed>=AE_TIMEOUT_MS;
    }
}
