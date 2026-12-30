# تسليم WF2409E — إطلاق v2.0.3 عبر GitHub Actions — 2026-12-30

## الهدف ومعيار القبول
تعبئة كلمة مرور الراوتر من خزنة بيومترية محلية على الأجهزة المدعومة، دون زرّ خارجي. معيار النشر هو نجاح GitHub Actions للوسم `v2.0.3` وظهور `NetisRouterController-v2.0.3-release.apk` الموقّع. معيار اختبار الجهاز: على Xiaomi HyperOS، احفظ ببصمة بعد دخول ناجح، ثم تحقّق من الحقل الفارغ عند إعادة الدخول، ومن نجاح التعبئة بلا كيبورد، ومن فتح الكيبورد عند الإلغاء.

## التغييرات المكتملة
- التحديث السابق للتعريب وصل إلى **666 مفتاحاً متطابقاً** في العربية والإنكليزية. أُضيفت لاحقاً موارد «حول التطبيق» والمطوّر، ثم نصوص التوثيق البيومتري باللغتين.
- انتقلت نصوص الشاشات والنماذج والمحرّرات ورسائلها إلى [الموارد الأساسية](../../app/src/main/res/values/interface_text.xml) و[الموارد العربية](../../app/src/main/res/values-ar/interface_text.xml)، مع الحفاظ على المتغيّرات وصيغ الجمع وأوصاف الوصول وقيم بروتوكول الراوتر.
- [القوائم والحوارات](../../app/src/main/java/com/qusay/netiscontroller/ui/components/PulseOverlays.kt) بتورّث إعداد لغة التطبيق وبتقرأ النصوص عبر `stringResource` مباشرةً؛ ما في `Runtime Translation Mask` أو `String Interceptor`.
- [خزنة البصمة](../../app/src/main/java/com/qusay/netiscontroller/data/security/BiometricCredentialStore.kt) تربط كل سجل بهوية الراوتر وتستخدم `BiometricPrompt.CryptoObject` لكل حفظ وتعبئة. لا تدخل كلمة المرور في النسخ الاحتياطي أو حالة الواجهة المحفوظة. `Credential Manager` خيار إضافي، وزر الدخول يبقى يدوياً.
- [ImeViewport](../../app/src/main/java/com/qusay/netiscontroller/ui/components/ImeViewport.kt) هو المالك الوحيد لـ`imePadding()`؛ بيُستخدم بجذر التطبيق وبكل نافذة حوار مستقلة. الخلفية برا المساحة المتحركة، والتمرير والرسم بيقرؤوا القيم المتحركة بدون إعادة تركيب كل إطار.
- [منسّق التركيز](../../app/src/main/java/com/qusay/netiscontroller/ui/components/ImeRelocation.kt) بينتظر استقرار الـInsets وإطار التخطيط التالي قبل طلب التمرير، وبيلغي الطلب إذا الحقل فقد التركيز.
- [إعدادات الإصدار](../../app/build.gradle.kts) مضبوطة على `2.0.3` و`versionCode = 5`، مع إيقاف `isMinifyEnabled` و`isShrinkResources` والإبقاء على [قواعد ProGuard](../../app/proguard-rules.pro). بيانات التوقيع تُقرأ من متغيرات البيئة فقط.
- [روابط المطوّر](../../app/src/main/java/com/qusay/netiscontroller/ui/components/DeveloperSocialLinks.kt) بتستخدم `Intent.ACTION_VIEW` لفتح فيسبوك وجيت هب بمتصفح خارجي، من دون تغيير مسار تسجيل الدخول أو تخزين كلمات المرور.
- [سير عمل الإصدار](../../.github/workflows/build-apk.yml) بيجهّز Android SDK عبر `android-actions/setup-android@v3` قبل البناء. بيحذف مفتاح التوقيع حتى عند الفشل، وبيتحقّق من التوقيع والنسخة قبل نشر ملف الـAPK عند دفع الوسم.
- [سجل التغييرات](../../CHANGELOG.md) بيلخّص تغييرات الإصدارات.

## التحقّق والنتائج
- في جلسة التعريب السابقة، نجح `AAPT2` بتجميع الموارد وربطها. فحص XML أكّد تطابق المفاتيح وأنواعها، والمتغيّرات وأحجام القوائم وصيغ الجمع.
- في الجلسة السابقة أيضاً، نجح التجميع المباشر لـ`Kotlin 1.9.22` مع `Compose Compiler 1.5.8`، ونجحت **40/40** من اختبارات الوحدة المرتبطة بالتعريب عبر `JUnitCore`.
- اختبارات القوائم والحوارات تَجمّعت لكن ما انشغّلت على جهاز؛ غياب ومضة لغة وظهور الواجهة بصرياً بالعربي والإنكليزي لسه مو مختبرين على جهاز. ما شغّلنا `Gradle` ولا `ADB` محلياً.
- تأكّد وجود أسماء أسرار التوقيع الأربعة ضمن GitHub Actions من دون قراءة قيمها؛ صلاحية المفتاح وكلمات المرور بتثبت بالبناء السحابي فقط.
- [تشغيل تاريخي سابق](https://github.com/qusaykhadour/netis-router-controller/actions/runs/52699035255) فشل قبل البناء لأن `sdkmanager` مو موجود على المسار. الوسم السابق ما تغيّر.
- [اختبارات تنسيق IME](../../app/src/test/java/com/qusay/netiscontroller/ui/components/ImeRelocationTest.kt) بتتحقق من تأجيل التمرير، إغلاق الكيبورد، وفقدان التركيز. بتشتغل سحابياً قبل التوقيع؛ مؤشرات 60/120 FPS لسه بدها قياس على أجهزة فعلية.

## متابعة الإطلاق السحابي
1. تابِع تشغيل `main` وتشغيل الوسم `v2.0.3` في [GitHub Actions](https://github.com/qusaykhadour/netis-router-controller/actions/workflows/build-apk.yml).
2. تأكّد من فحص التوقيع واسم الملف المرفق على [صفحة الإصدار v2.0.3](https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.0.3)، ولا تعتبر وجود الوسم لوحده إثبات نشر. راجع البصمة والحجم في [إشعار الملكية](../../COPYRIGHT.md).

## القيود والمراجع
- ممنوع تشغيل `Gradle` أو `ADB` محلياً. لا تعتمد على نتائج النسخ السابقة كدليل على بناء نسخة الإصدار الجديدة أو توقيعها.
- لا تطبع أو تلتزم بقيم الأسرار أو ملفات مفاتيح التوقيع؛ خَلّيها محصورة بإعدادات GitHub Actions.
- [أرشيف الجرد والتسليمات السابقة](HANDOFF-history-2026-12-30.md).
