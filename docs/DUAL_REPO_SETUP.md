# دليل إعداد مستودعي R-sillk و R-sillk-apk والتوقيع الثابت

## 1. فصل المستودعين (قرار معماري إلزامي)

| المستودع | الوظيفة الوحيدة | المحتوى المسموح |
| :--- | :--- | :--- |
| **`R-sillk-apk`** | استضافة تطبيق Android وإصداراته | شفرة Kotlin، Gradle، الموارد، الاختبارات، GitHub Actions، Releases، `app-update.json` |
| **`R-sillk`** | مكتبة المهارات المركزية | `library.manifest.json`، `categories.json`، مجلد `skills/`، و`docs/` لإرشادات الإدارة |

> التطبيق يرفض برمجياً أي محاولة لاستيراد أو دفع المهارات نحو مستودع `R-sillk-apk`، ويفحص التحديثات حصراً من `R-sillk-apk`.

## 2. أسرار التوقيع المطلوبة في `R-sillk-apk`

لا ترفع أبداً ملف `.jks` أو كلمات المرور إلى المستودع. أضفها داخل **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64`: محتوى ملف keystore محوّلاً إلى Base64.
- `ANDROID_KEYSTORE_PASSWORD`: كلمة مرور مخزن المفاتيح.
- `ANDROID_KEY_ALIAS`: اسم الـ Alias.
- `ANDROID_KEY_PASSWORD`: كلمة مرور المفتاح.

> انسخ الملف `docs/R_SILLK_APK_RELEASE_WORKFLOW.yml` إلى `.github/workflows/release.yml` داخل مستودع `R-sillk-apk`.
> حافظ على `applicationId` نفسه وارفع `versionCode` في كل إصدار. عند النشر على Google Play استخدم Play App Signing منفصلاً عن مفاتيح APK اليدوية لأن الشهادة الموقّعة على المتجر تختلف ما لم ترفع مفتاحك الأصلي كـ App Signing Key.

## 3. رمز الوصول في التطبيق (Fine-grained PAT)

من حساب GitHub أنشئ **Fine-grained Personal Access Token** مقصوراً على المستودعات المطلوبة فقط:
- للسحب فقط: `Metadata: Read` + `Contents: Read`.
- للسحب والدفع: `Metadata: Read` + `Contents: Read and write`.

يُخزّن الرمز داخل التطبيق مشفراً بواسطة **Android Keystore (AES-256-GCM)** ولا يُعرض مرة أخرى بعد حفظه.
