# MiScale Bridge

A personal-use Android app that listens for **Xiaomi Body Composition Scale
S400** (model `MJTZC01YM`, market name `yunmai.scales.ms103`/`ms104`) BLE
broadcasts, computes body composition locally, and writes the result to
**Android Health Connect**.

Everything runs on-device, and the app uploads nothing. If Android's own backup
is on, it includes the weigh-in history, but not the scale's key or your
profile.

---

## Setup

### 1. Get your scale's bindkey

The S400 encrypts its BLE measurement broadcasts with a 16-byte key that's
generated when you first pair the scale to a Xiaomi account. You need to
extract this key once.

1. Pair the scale in **Mi Home** / **Xiaomi Home** / **Mi Fitness** so the
   cloud generates a bindkey.
2. Run one of the open-source [Xiaomi Cloud token extractors][extractor]
   against your Xiaomi account — every BLE device is listed with its MAC and
   bindkey.
3. Note the 32-hex-char bindkey and the MAC address (`AA:BB:CC:DD:EE:FF`).

Unbinding and rebinding the scale in the Xiaomi app rotates the key.

[extractor]: https://github.com/PiotrMachowski/Xiaomi-cloud-tokens-extractor

### 2. Build and install the app

Open the project in Android Studio (Meerkat 2024.3.1 Patch 1 or newer) and Run,
or from the CLI:

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Requires JDK 17 to 23 and the Android SDK with `platforms;android-36` +
`build-tools;35.0.0`. The Gradle wrapper handles the rest.

### 3. Configure on the phone

1. **Open the app** — it opens to the **Now** tab and lists what is
   missing: your profile and the Bluetooth permission.
2. **Settings tab** — paste scale MAC, paste bindkey, fill in height / age /
   sex / profile id (the slot you use on the scale, usually `1`), tap **Save**.
   The app skips weigh-ins from other profiles.
3. **Back on Now** — tap **Grant Bluetooth permission** (Android 11 and
   older ask for location instead). The scanner auto-starts; the top-right dot
   turns green (`ready`) once it sees the scale.
4. **Toggle Auto-write to Health Connect** to **ON**. This opens the Health
   Connect permission screen — enable all six toggles. The auto-write switch
   only stays on if every permission is granted.

That's it. No "Start scan" or "Save" buttons after this — with the app open,
each weigh-in is picked up on its own.

## Daily use

1. **Open the app.** It listens only while it is on the screen. The **Now** tab
   keeps the screen from turning off.
2. **Step on the scale.** The status dot turns blue (`measuring`) and
   "Measuring…" appears in the app.
3. **Wait until the scale displays a final weight** (~15 s).
4. **Step off.** The Now tab updates with weight + BMI + body composition, and
   (with auto-write on) the record is pushed to Health Connect.

If the scale recognized another profile, the app skips the weigh-in and the Now
tab shows that profile's number next to the one in Settings. If it was you,
correct the profile id in Settings; that applies from the next weigh-in.

Open Health Connect to see your weight history accumulate. The **History** tab
in MiScale Bridge keeps every weigh-in of your profile, whether or not it was
written to Health Connect. Tap one to see all its values, its exact time and where
it came from.

**Import** on the History tab adds the weigh-ins already in Health Connect,
from this app and others; those from another app show its name. It asks for read
access the first time. You can run it again at any time: weigh-ins received from
the scale are never overwritten. One that this app had saved to Health Connect
gets its check mark if it was missing.

**Delete**, on the page of a weigh-in, asks before it removes anything:

- A weigh-in that this app saved to Health Connect is deleted there too. If
  that fails, the weigh-in stays in the app, which tells you so.
- A weigh-in imported from another app is deleted only here, because an app can
  delete only its own records. The next import brings it back unless you also
  delete it in that app or in Health Connect.

## Backup

**Export to file** and **Import from file**, at the bottom of the **Settings**
tab, save and restore the scale's MAC address and bindkey, your profile, the
auto-write switch and all weigh-ins.

The file is **not encrypted**: anyone who has it can read your scale's bindkey
and your weigh-ins.

An import deletes nothing and writes nothing to Health Connect. A weigh-in
already in the app stays as it is, unless it came from Health Connect and the
backup has the scale's own reading of it. If the app already has different
settings, it asks whether to replace them. A file that is damaged or comes from
a newer version of the app is refused whole.

## What gets written to Health Connect

Up to six records per weigh-in, all tagged with manufacturer "Xiaomi", model
"MJTZC01YM":

- **Weight** (kg)
- **Body Fat** (%)
- **Lean Body Mass** (kg)
- **Body Water Mass** (kg)
- **Bone Mass** (kg)
- **Basal Metabolic Rate** (kcal/day, stored as power)

A weigh-in without an impedance reading gives only the weight and an estimated
basal metabolic rate.

While the app is running, it writes each weigh-in only once, recognized by
profile id and the scale's timestamp.

## What's shown in the app but NOT written

The Now tab displays more than Health Connect can store. These extras stay in
the app:

- **BMI**
- **Skeletal muscle mass** (Janssen 2000)
- **Protein** (Wang 1999)
- **Visceral fat rating** (Zepp empirical)
- **Water compartments** ECW / ICW / BCM / ECW-TBW ratio — derived from the
  dual-frequency impedance signal
- **Impedance** at both frequencies

Health Connect has no record type for any of these.

## Accuracy

Compared with the Xiaomi Home app for the same weigh-in, body fat typically
lands within 1 percentage point, water and BMR within 2 %, and bone within 5 %.
Skeletal muscle, visceral fat and protein differ more — Xiaomi applies
proprietary corrections that haven't been publicly reverse-engineered. The
formulas are sourced from [dckiller51/bodymiscale][bms] (Apache 2.0) and run
entirely on-device.

[bms]: https://github.com/dckiller51/bodymiscale

## Distribution

Personal **side-load only**. The app is set up for use on your own phone:

- **Google Play** distribution would additionally require the
  [Health Apps Declaration form][declare], a published privacy policy, a
  filled-in Data Safety section, and a justification for the permission to see
  all installed apps, which the import uses to name the source of each record.
- The protocol decoding is community reverse-engineering, not a vendor
  partnership; firmware updates to the S400 could change the payload layout.

[declare]: https://developer.android.com/health-and-fitness/health-connect/publish

## Disclaimer

This project is independent community work and is not affiliated with,
endorsed by, or sponsored by Xiaomi Inc. or Huami / Zepp. The Bluetooth
protocol decoding is interoperability research; *Xiaomi*, *Mi*, *Mi Fit*,
*Xiaomi Home*, *MJTZC01YM*, and other product or model names are trademarks
of their respective owners and are used here solely to identify the device
this app interoperates with.

Licensed under [Apache License 2.0](./LICENSE). Body-composition formulas
are ported (Apache 2.0) from
[dckiller51/bodymiscale](https://github.com/dckiller51/bodymiscale).

## For developers

Developer notes — BLE protocol gotchas, design decisions, version coupling and
conventions — live in **[AGENTS.md](./AGENTS.md)**.
