package com.adasa.core;

/** Device-independent bounded capture sequencing. A timeout is a fallback,
 * not evidence that the lens is focused or the exposure has converged. */
public final class CaptureTiming {
    public static final long AF_TIMEOUT_MS=650, AE_TIMEOUT_MS=1250, METER_TIMEOUT_MS=1600, SHOT_TIMEOUT_MS=9000;
    public static final long FAST_METER_TIMEOUT_MS=300, NORMAL_AE_GRACE_MS=200;
    private CaptureTiming(){}
    public static boolean fastPath(boolean fresh,boolean afReady,boolean aeReady,boolean flashOff,boolean prioritizeSpeed){
        // Speed mode may use continuous AF without actively locking it. Explicit tap focus never opts in.
        return fresh&&aeReady&&flashOff&&(afReady||prioritizeSpeed);
    }
    public static long meterTimeout(boolean fast,boolean flashOff){
        return flashOff?(fast?FAST_METER_TIMEOUT_MS:AF_TIMEOUT_MS+NORMAL_AE_GRACE_MS):METER_TIMEOUT_MS;
    }
    public static boolean normalExposureReady(boolean stateKnown,boolean converged,long elapsed){
        return !stateKnown||converged||elapsed>=NORMAL_AE_GRACE_MS;
    }
    public static boolean focusReady(boolean stateKnown,boolean locked,long elapsed){
        return !stateKnown||locked||elapsed>=AF_TIMEOUT_MS;
    }
    public static boolean needsPrecapture(boolean usesFlash){
        return usesFlash;
    }
    public static boolean exposureReady(boolean stateKnown,boolean sawPrecapture,boolean inPrecapture,long elapsed){
        return !stateKnown||(sawPrecapture&&!inPrecapture)||elapsed>=AE_TIMEOUT_MS;
    }
}
