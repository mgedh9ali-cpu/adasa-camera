package com.adasa.core;

/** No experimental computational processing is enabled until a same-device comparison passes. */
public final class QualityPolicy {
    private QualityPolicy(){}
    public static final boolean CLARITY_VALIDATED=false;
    public static int frames(boolean clarityRequested){return clarityRequested&&CLARITY_VALIDATED?4:1;}
    public static boolean enhance(boolean clarityRequested){return frames(clarityRequested)==4;}
    public static int sharpening(boolean clarityRequested){return enhance(clarityRequested)?1:0;}
}
