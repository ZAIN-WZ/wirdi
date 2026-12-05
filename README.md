# وردي 🌿

**رفيقك اليومي للورد — بلا إنترنت، بلا حساب، بلا سحابة.**

تطبيق أندرويد خفيف لمتابعة أوراد الذكر وورد القرآن، مع أداة في لوحة KDE Plasma
تعرض حالتك وتزامنها مع الهاتف عبر شبكة Wi‑Fi المحلية.

**الموقع:** [zain-wz.github.io/wirdi](https://zain-wz.github.io/wirdi/) — شرح كامل، لقطات، وروابط تحميل.

<p align="center">
  <img src="docs/screenshots/android-main.png" width="240" alt="الشاشة الرئيسية">
  <img src="docs/screenshots/android-stats.png" width="240" alt="الإحصاءات">
  <img src="docs/screenshots/panel-widget.png" width="240" alt="أداة اللوحة">
</p>

## المزايا

- **أوراد الذكر** بعدد مطلوب لكل ورد، تُصفَّر يوميًا.
- **ورد القرآن** بخطة صفحات وتقدّم الختمة.
- **سلسلة يومية 🔥** وإحصاءات آخر ٧ أيام.
- **منبه وتذكيرات** تتوقف عند إتمام اليوم.
- **مزامنة محلية** مع الكمبيوتر، والهاتف هو المصدر الوحيد للحقيقة.
- **نسخة احتياطية** كاملة بصيغة JSON من أسفل الإعدادات (تصدير واستيراد).
- **خفيف**: Java أصلي بلا Gradle ولا AndroidX، وأقل من ١ ميغابايت.

## التحميل

> الإصدار الحالي: تطبيق الهاتف **1.7.2** — نسخة الكمبيوتر (لينكس) **1.7**

### تطبيق الهاتف (Android 8.0+)

| المصدر | الرابط |
|---|---|
| GitHub | https://github.com/ZAIN-WZ/wirdi/releases/download/v1.7.2/wirdi-1.7.2.apk |
| jsDelivr | https://cdn.jsdelivr.net/gh/ZAIN-WZ/wirdi@v1.7.2/dist/wirdi-1.7.2.apk |
| raw.githack | https://raw.githack.com/ZAIN-WZ/wirdi/v1.7.2/dist/wirdi-1.7.2.apk |
| gh-proxy | https://gh-proxy.com/https://raw.githubusercontent.com/ZAIN-WZ/wirdi/v1.7.2/dist/wirdi-1.7.2.apk |

**SHA-256:** `ac3797283d297dbc6311bdae864793315155055fb4017fc7a7fd4147db653220`

### نسخة الكمبيوتر — لينكس (فيدورا KDE)

| الملف | GitHub | jsDelivr |
|---|---|---|
| RPM | [wirdi-desktop-1.7-1.noarch.rpm](https://github.com/ZAIN-WZ/wirdi/releases/download/v1.7.2/wirdi-desktop-1.7-1.noarch.rpm) | [تحميل](https://cdn.jsdelivr.net/gh/ZAIN-WZ/wirdi@v1.7.2/dist/wirdi-desktop-1.7-1.noarch.rpm) |
| المصدر | [wirdi-desktop-1.7.tar.gz](https://github.com/ZAIN-WZ/wirdi/releases/download/v1.7.2/wirdi-desktop-1.7.tar.gz) | [تحميل](https://cdn.jsdelivr.net/gh/ZAIN-WZ/wirdi@v1.7.2/dist/wirdi-desktop-1.7.tar.gz) |

```
160ee2d714bf106755e208df298901182023fc6a3a1143d1d314330955b26bc7  wirdi-desktop-1.7-1.noarch.rpm
dbd245f0f7735c85e2a9bf9c13ad28c775ece818aed16c490999dccee633fe3f  wirdi-desktop-1.7.tar.gz
```

> كل الروابط تعرض الملف نفسه بالبصمة نفسها. إن لم يعمل أحدها جرّب الآخر.

## التحقق من الملف

- **بصمة APK (SHA-256):** `ac3797283d297dbc6311bdae864793315155055fb4017fc7a7fd4147db653220`
- **شهادة التوقيع (SHA-256):** `15:38:76:2F:F2:C0:F6:E8:20:10:2A:71:78:8F:BC:4F:5D:A2:EE:DC:94:DE:53:9D:27:33:F7:7F:1E:7F:CC:F6`
- **[شهادة التوقيع (PEM)](docs/assets/wirdi-signing-cert.pem)**

للتحقق على الحاسوب:

```bash
sha256sum wirdi-1.7.2.apk
apksigner verify --print-certs wirdi-1.7.2.apk
```

> رسالة **Play Protect** («قد يكون التطبيق ضارًا») طبيعية لأي APK جديد من خارج
> Google Play، وليست نتيجة فحص فيروسات. وردي لا يطلب جهات الاتصال أو الموقع
> أو الرسائل أو الكاميرا أو التخزين. اضغط «مزيد من التفاصيل» ← «تثبيت على أي حال».

## تثبيت الهاتف

1. نزّل `wirdi-1.7.2.apk` وافتحه.
2. اسمح بالتثبيت من المصدر الذي فتحت منه الملف.
3. إن ظهر تحذير **Play Protect**: «مزيد من التفاصيل» ← «تثبيت على أي حال».
4. على سامسونج أوقف **Auto Blocker** مؤقتًا ثم أعد تفعيله.
5. افتح التطبيق وامنحه الإشعارات، وألغِ قيود البطارية، واسمح بالتنبيهات الدقيقة.

## تثبيت الكمبيوتر (لينكس — فيدورا KDE)

```bash
sudo dnf install ./wirdi-desktop-1.7-1.noarch.rpm
wirdi-setup
```

`wirdi-setup` يضيف أداة **وردي** إلى لوحة KDE ويشغّل الخدمة.
إن لم تظهر: زر الفأرة الأيمن على اللوحة ← إضافة أدوات ← «وردي».

> يحتاج **لينكس مع KDE Plasma 6** (المختبرة على **فيدورا KDE**). لا يوجد إصدار ويندوز أو ماك حاليًا. على توزيعة أخرى استخدم الأرشيف المصدري:
> `tar xzf wirdi-desktop-1.7.tar.gz && cd wirdi-desktop-1.7 && ./install.sh`

## الاقتران

1. على الكمبيوتر: `wirdi-pair` — يظهر رمز من ٦ أرقام.
2. على الهاتف: **الإعدادات ← المزامنة مع الكمبيوتر ← ربط الكمبيوتر**.
3. اضغط **ابحث عن الكمبيوتر**، ثم أدخل الرمز واضغط **ربط**.

بعدها تتزامن الحالة فورًا، ويعيد الكمبيوتر الاتصال تلقائيًا بعد الإقلاع أو
تغيّر عنوان IP، وتُحفظ تعديلاته أثناء الانقطاع وتُطبَّق عند العودة.

## الخصوصية

لا حساب، لا إعلانات، ولا اتصال بأي خادم خارجي. المزامنة داخل شبكة Wi‑Fi
المحلية فقط، والبيانات محفوظة على جهازك. ومن أسفل الإعدادات يمكنك تصدير
نسخة احتياطية كاملة بصيغة JSON واستيرادها متى شئت.

## صناعة

صُنع «وردي» بمساعدة **الذكاء الاصطناعي**: الكود والواجهة والتوثيق، ثم راجعه
واختبره مطوّر بشري قبل النشر.

## الترخيص

[MIT](LICENSE) — استخدمه وعدّله وانشره مع ذكر المصدر.
