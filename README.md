# TEMO

**Make it easy for you**

تطبيق أندرويد لمعاينات مكافحة الآفات: ترسم المكان من فوق بالكاميرا (ARCore) أو بإيدك، وتحط المحطات والمصايد على الحوائط وفي السقف بترقيم تلقائي، وتطلع تقرير PDF أو صورة.

An Android app for pest-control site surveys: capture a top-down floor plan with the camera (ARCore) or draw it by hand, place traps and stations with automatic numbering, and export a PDF or image report.

## لقطات / Screenshots

<p>
  <img src="docs/screenshots/history.jpg" width="260" alt="History — saved site surveys">
  <img src="docs/screenshots/plan.jpg" width="260" alt="Plan detail — floor plan with placed items and summary">
  <img src="docs/screenshots/settings.jpg" width="260" alt="Settings — capture and plan options">
</p>

## العناصر / Item types

| الرمز | النوع | الشكل الافتراضي |
|---|---|---|
| L | مصيدة ضوئية — Light trap | مربع |
| F | مصيدة بيولوجية — Biological trap | دائرة |
| B | محطة طُعم — Bait station | مربع مصمت |
| G | لاصق سقف — Ceiling glue board | دائرة مصمتة |

الحرف والشكل يتغيروا من الضبط.

## البناء / Build

Requirements: JDK 17+, Android SDK 35.

```bash
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew recordPaparazziDebug   # screenshots of every screen (no device needed)
```

## الهيكل / Structure

```
app/src/main/java/com/temo/app/
  model/    data (Plan, Wall, Item…) and geometry
  data/     on-device JSON storage
  render/   plan drawing, PDF/PNG report, logo background removal
  ar/       ARCore camera + reticle
  ui/       Compose screens: History, Capture, Settings, Editor, Export
```

كل البيانات على الموبايل. من غير حسابات ولا إنترنت.
All data stays on the phone. No accounts, no network.
