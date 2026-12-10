# Research / المصادر
- [Xiaomi Redmi Note 14 specifications](https://www.mi.com/global/product/redmi-note-14/specs/) — عتاد المرجع: 108MP ودمج تسعة بكسلات؛ 1080p.
- [MediaTek Helio G99](https://www.mediatek.com/products/smartphones/mediatek-helio-g99) — ISP وقدرات المعالجة والفيديو.
- [CameraCharacteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics) — التحقق من الاختلافات لكل كاميرا والقدرات منفصلة.
- [CameraX releases](https://developer.android.com/jetpack/androidx/releases/camera) — مرجع مستقبلي للتوافق، الإصدار 1.6.2؛ alpha الحالي مباشر Camera2 لتقليل التبعيات.
- [CameraX extensions](https://developer.android.com/media/camera/camerax/extensions-api) — HDR/Night/Bokeh حسب دعم الشركة؛ لا افتراض مسبق.
- [CameraX ZSL](https://developer.android.com/media/camera/camerax/take-photo/zsl) — زمن التقاط منخفض مشروط بإمكانات reprocessing.
- [Hasinoff et al., SIGGRAPH Asia 2016, HDR+](https://research.google/pubs/burst-photography-for-high-dynamic-range-and-low-light-imaging-on-mobile-cameras/) — burst constant exposure, alignment, fusion and denoising; ليس نقل كود Google.
- [Google, Handheld Mobile Photography in Very Low Light](https://research.google/pubs/handheld-mobile-photography-in-very-low-light/) — motion metering وعدد الإطارات والتعريض.
- [Google Night Sight](https://research.google/blog/night-sight-seeing-in-the-dark-on-pixel-phones/) — white balance، motion، merge.
- [Apple iPhone 16 specs](https://support.apple.com/en-euro/121029) — مرجع فلسفة معالجة تلقائية لا إعادة إنتاج تصميم/خوارزميات خاصة.
- [Open Camera](https://opencamera.org.uk/) — مقارنة HDR، manual controls، GPLv3+؛ لا نسخ كود في alpha.
- [OpenCV license](https://opencv.org/license/) — Apache 2.0 منذ 4.5؛ مرشح للمحاذاة وإزالة التشويش.
- [AGP compatibility](https://developer.android.com/build/releases/about-agp) — Gradle 8.13 مع AGP 8.13.

## تحديث 0.3: تطبيق المبادئ لا نسخ خوارزمية خاصة
- [Apple Photonic Engine](https://www.apple.com/newsroom/2022/09/apple-introduces-iphone-14-and-iphone-14-plus/): الدمج المبكر قبل انتهاء المعالجة. لا تتيح Apple تنفيذها الخاص، ولا يمكن محاكاته حرفياً على معالج مختلف.
- [Google HDR+ paper](https://research.google/pubs/burst-photography-for-high-dynamic-range-and-low-light-imaging-on-mobile-cameras/): عدة إطارات متقاربة التعريض، محاذاة وإزالة ضوضاء وtone mapping. في 0.3 استخدمنا إطارين JPEG في وضع مستقل، لا RAW/HDR.
- [Android capture sessions](https://developer.android.com/media/camera/camera2/capture-sessions-requests): مزج طلب الالتقاط مع طلب المعاينة وتوجيه اللقطة إلى سطح المعاينة لتخفيف الانقطاع.
- [Android CaptureRequest](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest): اختيار FAST للمعاينة وخيارات الجودة حسب capabilities.
- [Android CameraDevice](https://developer.android.com/reference/android/hardware/camera2/CameraDevice): HDR/Night الخاص بالمصنّع وYUV/PRIVATE reprocessing للـ ZSL، فقط عند إعلان الدعم؛ المرحلة التالية.
