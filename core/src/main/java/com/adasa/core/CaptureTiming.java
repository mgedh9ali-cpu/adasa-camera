package com.adasa.core;

/** Device-independent bounded capture sequencing. A timeout is a fallback,
 * not evidence that the lens is focused or the exposure has converged. */
public final class CaptureTiming {
    public static final long AF_TIMEOUT_MS=650, AE_TIMEOUT_MS=1250, METER_TIMEOUT_MS=1600, SHOT_TIMEOUT_MS=9000;
    public static final long FAST_METER_TIMEOUT_MS=300, NORMAL_AE_GRACE_MS=200;
    public enum Mode {
        FAST("أسرع",300,200), BALANCED("متوازن",500,350), QUALITY("جودة",850,650);
        public final String label;public final long deadline,focusTimeout;
        Mode(String label,long deadline,long focusTimeout){this.label=label;this.deadline=deadline;this.focusTimeout=focusTimeout;}
    }
    private CaptureTiming(){}
    /** Adaptive policy avoids four JPEGs in balanced mode; explicit quality remains available. */
    public static int smartFrameCount(int policy,Mode mode,int iso,long exposureNs){
        if(mode==Mode.FAST)return 1;
        if(policy==1||policy==2||policy==4)return policy;
        if(iso<=0||exposureNs<=0||exposureNs>33_333_333L||iso<400)return 1;
        return mode==Mode.QUALITY&&iso>=800?4:2;
    }
    public static long meterTimeout(Mode mode,boolean flashOff){return flashOff?mode.deadline:METER_TIMEOUT_MS;}
    public static boolean focusReady(Mode mode,boolean stateKnown,boolean locked,long elapsed){
        return !stateKnown||locked||elapsed>=mode.focusTimeout;
    }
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
