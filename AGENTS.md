# Working on MiScale Bridge

MiScale Bridge is a single-module Android app (Kotlin, Jetpack Compose) that decrypts the Bluetooth
broadcasts of a Xiaomi S400 scale, computes body composition on the phone and writes it to Health
Connect. `README.md` is the user overview.

This file holds what no single source file shows: protocol gotchas, rules that span files, and the
reasons behind decisions. Where a file's own comments carry the detail, the rule is stated here once
and the file is named.

## Scale protocol

Everything known about the protocol comes from community reverse engineering, and a firmware update
could change it. `MiBeaconDecryptor` documents the frame layout and `S400Parser` the payload.

- **The nonce takes the Bluetooth source address.** The S400 leaves the address out of its encrypted
  frames, and `parseFrame` fills the missing field with zeros. A nonce built from that field fails
  with `mac check in CCM failed`, the same error a wrong bindkey gives.
- **One weigh-in arrives in more than one frame.** After the main reading, the scale sends a second
  impedance with weight and heart rate at zero. `WeighIns` merges it into the main reading;
  published on its own, it would show a weight of 0 kg.
- **The scale sometimes sends an encrypted message with no weight and no impedance.** It carries a valid
  time and either the user's profile id or 0, so it looks like a weigh-in. `WeighIns` ignores it.
- **The "low" impedance is the higher frequency.** The name comes from xiaomi-ble, which labels the
  channels by value. `BodyComposition.kt` explains the physics and sorts the two values, so nothing
  relies on which field a value arrived in.
- **A measurement's time is the scale's clock**, which is often wrong. It is still the time stored in
  the history and in Health Connect, because every frame of one weigh-in shares it and both stores
  recognize the weigh-in by it.

## Scanning

- **The rate of unencrypted frames is the only early sign of a weigh-in.** The scale broadcasts faster
  while someone stands on it, seconds before the encrypted result. Stepping off causes the same burst,
  hence the cooldown after a result. `ScaleScanner` carries the rates and the thresholds, which were
  tuned on observed traffic.
- **The scan runs in low-latency mode** because the result is one short burst that a slower mode can
  miss.
- **`ScanController` alone starts and stops the scan**, from whether the app is on screen, the Bluetooth
  permission, Bluetooth itself and the saved scale. A start from anywhere else could leave a scan
  running in the background.
- **A screen timeout counts as leaving the app**, so the Now tab keeps the screen on while it scans or
  waits to start a scan. A rotation doesn't count: a restart would lose the weigh-in in progress.

## Body composition

The formulas in `BodyComposition.kt` are ported from the S400 mode of
[dckiller51/bodymiscale](https://github.com/dckiller51/bodymiscale) (Apache 2.0; keep the attribution
in the file header). **Don't replace them with the openScale "Mi Scale 2" constants:** on the S400
those give a lean mass far above body weight.

Compared with Xiaomi Home for the same weigh-in:

| Metric | Difference |
|---|---|
| BMI | same |
| Body fat % | within 1 pp |
| Water | within 2 % |
| Bone | within 5 % |
| BMR | within 2 % |
| Skeletal muscle | about 5 kg higher (Janssen overshoots foot-to-foot) |
| Visceral fat | about 3 points higher (different Zepp generation) |
| Protein | 10–15 % lower (different formula) |

The last three are known to be off. Don't add corrections for them unless the user asks for an
empirical calibration.

- **The UI reads `MiScaleApp.latestDerived`** and never calls `computeDerived` from a composable: the
  function logs every input and result, and a recomposition would repeat it.
- **A new field of the scale's reading that `computeDerived` uses belongs in `readingKey()` in
  `MiScaleApp`**, or a frame that changes only that field is neither shown nor stored. Height, age and
  sex are left out on purpose: an edit of the profile applies from the next weigh-in.
- **History rows store the derived values**, so a change to a formula leaves past weigh-ins as they
  were computed.

## Health Connect

- **The app writes only what the scale measured or what is computed from it.** Height is typed by the
  user, so the app doesn't claim authorship of it by writing a `HeightRecord`.
- **Heart rate is decoded and stored but not written.** One sample taken while standing on a scale,
  with no context such as resting or after exercise, adds little to a health record. Reconsider if
  samples are ever classified.
- BMI, skeletal muscle, protein, visceral fat and the water compartments have no record type.
- **The first write of a weigh-in is the one Health Connect keeps.** `HealthConnectWriter` skips
  later frames with the same profile id and time. It remembers them in memory only, and the records
  carry no client id, so Health Connect itself would accept a repeat after a restart.
- **A deletion covers only this app's records.** `deleteRecords` with a time range skips those of other
  apps, and `DeletionStep.kt` decides which weigh-ins it is called for. It needs all the write
  permissions, as auto-write does.
- **Health Connect is deleted from first, then the history.** The row is what lets the user try again
  after a failure, and a repeated deletion does no harm.
- **What stores or writes a weigh-in holds `weighInLock` in `MiScaleApp`**, or a deletion running at the
  same time could be undone. A restore from a file doesn't need it, as it adds only what the user asks
  to have back.
- **A deleted weigh-in is remembered in memory** by `WeighIns`, because the scale can still send its
  second impedance or repeat the main frame.
- **Turning auto-write on never writes the reading already on screen**, which may be old: a dialog asks
  first. This is why the auto-write flag is left out of the `distinctUntilChangedBy` key.
- **Each flow asks only for its own permissions:** auto-write for the write set, the import for the read
  set. A permission also has to be in the manifest, or Health Connect drops the request silently.
- **The import needs the history permission.** Without it Health Connect returns only the last 30 days
  and reports no error.
- **`QUERY_ALL_PACKAGES` is there for the import**, which shows the name of the app each record came
  from, and that set of apps is open-ended.

## History

- **An empty `rawHex` marks a row as imported from Health Connect.** Both imports, from Health Connect
  and from a file, and the History tab read it that way, so a row decoded from the scale must keep its
  raw bytes: an import can replace a row without them and leaves the others alone.
- **Rows are keyed by profile id and time, and the id comes from two places:** the scale's frame for a
  decoded weigh-in, the saved profile for an import. The two differ for weigh-ins stored before the
  saved id was changed, or before the app skipped other profiles. The import therefore looks for the
  scale's reading of one of the app's own records by exact time alone, whatever its id.
- **A scale reading without a mark can still be in Health Connect**, because older versions lost marks.
  Deleting one therefore also deletes the app's records at that second, where the permission allows it.
- **Only the app's own records mark a scale reading as saved.** Another app's record with a
  close time and the same weight stays a row of its own, because a wrong guess would hide a real entry.
  The import never removes a mark.
- **Imported records are joined by nearest time**, because other apps write body fat and the rest
  slightly after the weight. An imported row's BMI uses the height saved at the time of the import.
- **A schema change needs a version bump and a migration.** There is no destructive fallback, so the
  app crashes on an old database without one, and no schema is exported to test a migration against.
- Android's own backup includes the history database but not the settings, which hold the bindkey. A
  file exported from Settings restores both; without one, a new phone needs the scale set up again.
- **An import from a file writes nothing to Health Connect**, and turns auto-write on only once the app
  may write there. Without the permission, every write would fail while the switch showed on.

## Build and test

- **Versions that move together:** Health Connect's client sets the lowest `compileSdk` and Android
  Gradle plugin, the plugin sets the lowest Gradle and Android Studio, and KSP is built for one exact
  Kotlin version. Health Connect can't go back to 1.0 either, which lacks the
  `Metadata.autoRecorded` the writer uses.
- **Testing the scanner takes a real phone and a real scale:** the emulator can't receive the
  broadcasts. The database tests also run on a device; the rest are plain JVM tests.
- **Wireless debugging shows two ports.** `adb pair` takes the one on the pairing screen, which changes
  every time, and `adb connect` the one on the main screen.
- Log tags are the names of the source files. An import logs how many records of each type it read and
  matched, which shows why a row came in with only a weight.

## Non-goals

- **No foreground service.** The intended use is to open the app, step on the scale and watch the
  result. The scan stops when the app leaves the screen.
- **One profile.** The app skips a weigh-in whose profile id differs from the saved one, and the Now
  tab shows both numbers, so a wrong one in Settings is noticed. `WeighIns` alone decides this.
- **No Play Store release.** The manifest does what a side-loaded app needs; `README.md` lists what the
  store would also require.

## Open work

- **Calibration.** Fitting skeletal muscle, visceral fat and protein to Xiaomi's figures over many
  weigh-ins, per user, would close the gap in the table above.
- **A launcher icon.** The current one is a system placeholder.

## Comments and commits

- A comment gives the reason for a choice or context the code can't show, such as a byte layout, a
  formula's source or a distant call site. No summaries of the next lines, lists of a file's contents,
  section banners, incident stories or KDoc that restates a name. When unsure, leave it out.
- A commit has an imperative subject and a body that says why: the problem or constraint, and any
  trade-off. It doesn't restate the diff or tell how the work went.

## References

- [Bluetooth-Devices/xiaomi-ble](https://github.com/Bluetooth-Devices/xiaomi-ble): the canonical
  Python parser for MiBeacon and the S400
- [dckiller51/bodymiscale](https://github.com/dckiller51/bodymiscale): the body composition formulas
- [esphome PR #8524](https://github.com/esphome/esphome/pull/8524) by zry98: the original S400
  implementation for ESPHome
- [openScale wiki: Xiaomi Bluetooth Mi Scale](https://github.com/oliexdev/openScale/wiki/Xiaomi-Bluetooth-Mi-Scale):
  protocol background
- [MiBeacon v5 specification (pvvx)](https://github.com/pvvx/ATC_MiThermometer/blob/master/InfoMijiaBLE/Mijia%20BLE%20MiBeacon%20protocol%20v5.md)
- [ble_monitor: reverse engineering MiBeacon](https://home-is-where-you-hang-your-hack.github.io/ble_monitor/MiBeacon_protocol)
- [Health Connect: write data](https://developer.android.com/health-and-fitness/health-connect/write-data)
