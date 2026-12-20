# PulseChat 2.0

تطبيق مراسلة لحظي (Kotlin + Jetpack Compose + Firebase) بوضع التركيز، الغرف المؤقتة، والرسائل العاجلة.

## الميزات
- تسجيل الدخول: بريد + كلمة مرور، حساب Google، استعادة كلمة المرور.
- اتصال حقيقي لحظي عبر Firebase (Auth + Firestore) مع عمل دون إنترنت ومزامنة تلقائية.
- غرف دائمة ومؤقتة (24 ساعة)، إنشاء غرفة والانضمام بكود من 6 أحرف.
- رسائل: عادي / عاجل / سياق (تختفي بعد 10 دقائق).
- وضع التركيز لكل غرفة: لا يظهر ولا ينبّه إلا العاجل.
- إشعارات محلية (العاجل بأولوية عالية) مع طلب إذن الإشعارات.
- ثلاثة ثيمات من لوحات الألوان: عنبري، أزرق، أخضر ملكي (تُحفظ تلقائياً).

## الصلاحيات
INTERNET · ACCESS_NETWORK_STATE · POST_NOTIFICATIONS (Android 13+)

## الإعداد (مرة واحدة)
1. أنشئ مشروعاً في https://console.firebase.google.com
2. أضف تطبيق Android باسم الحزمة `com.pulsechat.app` وبصمة SHA-1 التالية (مفتاح ثابت داخل المشروع):
   `31:EB:8C:D0:D6:73:EA:67:F8:73:C8:8C:7D:2C:26:72:C4:49:AC:91`
3. Authentication ← Sign-in method: فعّل **Email/Password** و **Google**.
4. Firestore Database ← Create database، ثم تبويب Rules والصق محتوى `firestore.rules` واضغط Publish.
5. نزّل `google-services.json` **بعد** تفعيل Google وإضافة SHA-1، ثم:
   - إما ضعه في `app/google-services.json` وارفعه مع المستودع،
   - أو أضفه في GitHub: Settings ← Secrets ← Actions باسم `GOOGLE_SERVICES_JSON` (الصق محتواه كاملاً).

## البناء عبر GitHub
1. ارفع المشروع إلى مستودع GitHub (فرع main).
2. Actions ← Build Android APK ← Run workflow.
3. حمّل `pulsechat-debug-apk` من Artifacts.

## ملاحظة
الإشعارات تعمل أثناء تشغيل التطبيق (حتى في الخلفية القريبة). للإشعارات والتطبيق مغلق تماماً يلزم Firebase Cloud Messaging مع Cloud Functions.

## المطوّر
خضر أبو صالحه — mankhader@gmail.com
