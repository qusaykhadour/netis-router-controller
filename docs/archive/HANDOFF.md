# تسليم WF2409E — إطلاق v2.1.0 عبر GitHub Actions — 2026-12-30

## الهدف ومعيار القبول
نشر **GO Speed Test** وفحص وإشعارات تحديث التطبيق من **GitHub Releases** بالعربي والإنكليزي. معيار النشر هو نجاح GitHub Actions للوسم `v2.1.0` وظهور `NetisRouterController-v2.1.0-release.apk` الموقّع وتوثيق بصمته وحجمه الفعليين.

## التغييرات المكتملة
- [مقياس السرعة](../../app/src/main/java/com/qusay/netiscontroller/ui/screens/SpeedTestCard.kt) بيقيس زمن الاستجابة والتنزيل والرفع عبر Cloudflare عند الطلب، وبيحفظ آخر نتيجة مكتملة محلياً. اتصال القياس منفصل عن جلسة الراوتر.
- [تحديثات التطبيق](../../app/src/main/java/com/qusay/netiscontroller/data/internet/AppUpdates.kt) بتفحص آخر إصدار مستقر عند فتح التطبيق ودورياً بحوالي 24 ساعة حسب WorkManager. الإشعار بحاجة إذن عند اللزوم، و«حول التطبيق» فيه فحص يدوي وملاحظات الإصدار ورابطه. ما في تنزيل أو تثبيت تلقائي.
- [الموقع والمحاكي](../index.html) بيعرضوا الميزتين بعينات محلية فقط، من دون قياس إنترنت حقيقي أو طلبات GitHub API من المتصفح.
- التحديث السابق للتعريب وصل إلى **666 مفتاحاً متطابقاً** في العربية والإنكليزية. أُضيفت لاحقاً موارد «حول التطبيق» والمطوّر، ثم نصوص التوثيق البيومتري باللغتين.
- انتقلت نصوص الشاشات والنماذج والمحرّرات ورسائلها إلى [الموارد الأساسية](../../app/src/main/res/values/interface_text.xml) و[الموارد العربية](../../app/src/main/res/values-ar/interface_text.xml)، مع الحفاظ على المتغيّرات وصيغ الجمع وأوصاف الوصول وقيم بروتوكول الراوتر.
- [القوائم والحوارات](../../app/src/main/java/com/qusay/netiscontroller/ui/components/PulseOverlays.kt) بتورّث إعداد لغة التطبيق وبتقرأ النصوص عبر `stringResource` مباشرةً؛ ما في `Runtime Translation Mask` أو `String Interceptor`.
- [خزنة البصمة](../../app/src/main/java/com/qusay/netiscontroller/data/security/BiometricCredentialStore.kt) تربط كل سجل بهوية الراوتر وتستخدم `BiometricPrompt.CryptoObject` لكل حفظ وتعبئة. لا تدخل كلمة المرور في النسخ الاحتياطي أو حالة الواجهة المحفوظة. `Credential Manager` خيار إضافي، وزر الدخول يبقى يدوياً.
- [ImeViewport](../../app/src/main/java/com/qusay/netiscontroller/ui/components/ImeViewport.kt) هو المالك الوحيد لـ`imePadding()`؛ بيُستخدم بجذر التطبيق وبكل نافذة حوار مستقلة. الخلفية برا المساحة المتحركة، والتمرير والرسم بيقرؤوا القيم المتحركة بدون إعادة تركيب كل إطار.
- [منسّق التركيز](../../app/src/main/java/com/qusay/netiscontroller/ui/components/ImeRelocation.kt) بينتظر استقرار الـInsets وإطار التخطيط التالي قبل طلب التمرير، وبيلغي الطلب إذا الحقل فقد التركيز.
- [إعدادات الإصدار](../../app/build.gradle.kts) مضبوطة على `2.1.0` و`versionCode = 6`، مع إيقاف `isMinifyEnabled` و`isShrinkResources` والإبقاء على [قواعد ProGuard](../../app/proguard-rules.pro). بيانات التوقيع تُقرأ من متغيرات البيئة فقط.
- [روابط المطوّر](../../app/src/main/java/com/qusay/netiscontroller/ui/components/DeveloperSocialLinks.kt) بتستخدم `Intent.ACTION_VIEW` لفتح فيسبوك وجيت هب بمتصفح خارجي، من دون تغيير مسار تسجيل الدخول أو تخزين كلمات المرور.
- [سير عمل الإصدار](../../.github/workflows/build-apk.yml) بيجهّز Android SDK عبر `android-actions/setup-android@v3` قبل البناء. بيحذف مفتاح التوقيع حتى عند الفشل، وبيتحقّق من التوقيع والنسخة قبل نشر ملف الـAPK عند دفع الوسم.
- [سجل التغييرات](../../CHANGELOG.md) بيلخّص تغييرات الإصدارات.

## التحقّق والنتائج
- [اختبارات القياس والإصدارات](../../app/src/test/java/com/qusay/netiscontroller/data/internet/InternetMeasurementsTest.kt) مضافة لبوابة CI: نقل متوازٍ، إلغاء الطلب، رفض النقل غير الصالح، مقارنة الإصدارات واستبعاد المسودات وإصدارات المعاينة.
- في جلسة التعريب السابقة، نجح `AAPT2` بتجميع الموارد وربطها. فحص XML أكّد تطابق المفاتيح وأنواعها، والمتغيّرات وأحجام القوائم وصيغ الجمع.
- في الجلسة السابقة أيضاً، نجح التجميع المباشر لـ`Kotlin 1.9.22` مع `Compose Compiler 1.5.8`، ونجحت **40/40** من اختبارات الوحدة المرتبطة بالتعريب عبر `JUnitCore`.
- اختبارات القوائم والحوارات تَجمّعت لكن ما انشغّلت على جهاز؛ غياب ومضة لغة وظهور الواجهة بصرياً بالعربي والإنكليزي لسه مو مختبرين على جهاز. ما شغّلنا `Gradle` ولا `ADB` محلياً.
- تأكّد وجود أسماء أسرار التوقيع الأربعة ضمن GitHub Actions من دون قراءة قيمها؛ صلاحية المفتاح وكلمات المرور بتثبت بالبناء السحابي فقط.
- [تشغيل تاريخي سابق](https://github.com/qusaykhadour/netis-router-controller/actions/runs/52699035255) فشل قبل البناء لأن `sdkmanager` مو موجود على المسار. الوسم السابق ما تغيّر.
- [اختبارات تنسيق IME](../../app/src/test/java/com/qusay/netiscontroller/ui/components/ImeRelocationTest.kt) بتتحقق من تأجيل التمرير، إغلاق الكيبورد، وفقدان التركيز. بتشتغل سحابياً قبل التوقيع؛ مؤشرات 60/120 FPS لسه بدها قياس على أجهزة فعلية.

## متابعة الإطلاق السحابي
1. تابِع تشغيل `main` وتشغيل الوسم `v2.1.0` في [GitHub Actions](https://github.com/qusaykhadour/netis-router-controller/actions/workflows/build-apk.yml).
2. تأكّد من فحص التوقيع واسم الملف المرفق على [صفحة الإصدار v2.1.0](https://github.com/qusaykhadour/netis-router-controller/releases/tag/v2.1.0)، ولا تعتبر وجود الوسم لوحده إثبات نشر. مرجع البصمة والحجم هو [إشعار الملكية](../../COPYRIGHT.md).
3. اختبار الجهاز غير جزء من البناء السحابي: جرّب بدء قياس وإلغاءه، والتبديل بين العربية والإنكليزية، والفحص اليدوي على الإصدار الحالي، ثم الإشعار عند وجود إصدار مستقر أحدث وبعد منح الإذن.

## القيود والمراجع
- ممنوع تشغيل `Gradle` أو `ADB` محلياً. لا تعتمد على نتائج النسخ السابقة كدليل على بناء نسخة الإصدار الجديدة أو توقيعها.
- لا تطبع أو تلتزم بقيم الأسرار أو ملفات مفاتيح التوقيع؛ خَلّيها محصورة بإعدادات GitHub Actions.
- [أرشيف الجرد والتسليمات السابقة](HANDOFF-history-2026-12-30.md).
