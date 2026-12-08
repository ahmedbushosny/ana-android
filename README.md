# ANA | أنا — تطبيق أندرويد

غلاف أندرويد صغير حول نسخة ANA الأولى (PWA): الجوانب السبعة، العادات اليومية الصغيرة، حفظ محلي للتقدم والملاحظات، ورسائل تشجيعية.

- التطبيق يشحن ملفات الويب كما هي داخل الـ APK (`app/src/main/assets/www`) ويعرضها في WebView.
- يعمل بالكامل بدون إنترنت: لا يوجد إذن `INTERNET` في المانيفست.
- البيانات (`localStorage`) تبقى على الجهاز بعد إغلاق التطبيق.
- الواجهة عربية RTL، والاسم والأيقونة على الشاشة الرئيسية باسم ANA.

## البناء

كل بناء على `main` يبني APK ويضعه في صفحة Releases (workflow: `.github/workflows/android.yml`).

محليًا:

```
gradle assembleDebug
# الناتج: app/build/outputs/apk/debug/app-debug.apk
```

## التثبيت

1. نزّل `ANA-1.0-debug.apk` من صفحة Releases.
2. افتح الملف على الموبايل واسمح بـ "تثبيت تطبيقات من مصادر غير معروفة" لمرة واحدة.
3. لو ظهر تحذير Play Protect، اختر "تثبيت على أي حال".

## حدود معروفة

- التذكيرات تعمل فقط أثناء تشغيل التطبيق (أو في الخلفية طالما النظام لم يوقفه). لو التطبيق مقفول، مش هيجيلك تنبيه.
- التنبيهات الموثوقة في الخلفية تحتاج جدولة إشعارات محلية أصلية (AlarmManager/WorkManager) أو خادم Push.

## الشكل

- `app/src/main/java/com/ahmedbushosny/ana/MainActivity.java` — الـ WebView، تقديم الملفات من أصل `https://ana.local`، وإشعارات النظام.
- `app/src/main/assets/www/` — ملفات PWA كما وصلت (index.html, manifest.webmanifest, sw.js, icon.svg) + `ana-bridge.js` لوصل صفحة التذكيرات بإشعارات أندرويد.
