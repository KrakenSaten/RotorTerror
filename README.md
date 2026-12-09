# RotorTerror

A premium offline helicopter arcade game for Android, featuring motion
controls and first-class foldable display support.

RotorTerror for Android is an enhanced edition of RotorTerror, the helicopter
arcade game first written for the Doors handheld environment on the LILYGO
T-Display K230.

![Ion City on the main display](docs/screenshots/ion.jpg)

## Status

Pre-release.

| Milestone | Version | State |
| --- | --- | --- |
| M1 Genesis | v0.1.0 | Accepted on a Galaxy Z Flip8 as a development milestone ([record](docs/ACCEPTANCE.md)) |
| M2 Evolution | v0.2.0 | In review. Automated tests and emulator only; physical-device acceptance pending |

Changes are listed in the [changelog](CHANGELOG.md).

## Features

- **Arcade flight.** Automatic forward flight, a self-aiming cannon, homing
  rockets, a rechargeable shield and a combo multiplier up to x8.
- **Waves and hangar.** 26-second waves with themes (patrol, drone swarm,
  minefield, dart raid, armor column), a heavy gunship every third wave, and
  a hangar between waves that forecasts what comes next.
- **Three sectors, two times of day each.** Ember Coast, Violet Ridge and Ion
  City, then Ember Coast at midnight, Violet Ridge at dawn and Ion City in a
  storm.
- **Three difficulties** (Pilot, Ace, Terror) with a saved record for each.
- **Motion controls.** Gravity-relative tilt that takes your grip at take-off
  as neutral, with separate profiles for the cover and main displays
  ([details](docs/MOTION-CONTROLS.md)).
- **Foldables.** One adaptive layout for the main display, the near-square
  cover display and the half-folded tabletop posture. Folding or unfolding
  mid-flight pauses and keeps the run.
- **Pick up where you left off.** The run is saved in the hangar after every
  wave; CONTINUE works after the app is closed or the phone restarts.
- **Procedural presentation.** Vector artwork, per-pixel shader backdrops and
  a built-in synthesizer for effects and music; the game ships no image or
  audio files.
- **Offline.** No network permission, no accounts, no analytics.

## Controls

| Mode | Fly | Rockets |
| --- | --- | --- |
| Tilt (default) | Lower an edge of the phone; the gunship flies toward it | Tap anywhere |
| Touch | Left thumb: floating stick | Right thumb |
| Tabletop (half-folded) | Stick on the lower half | Trigger on the lower half |
| Keyboard / gamepad | Arrows, WASD or left stick | Space, Enter, A or R1 |

The cannon fires and aims on its own. Pause with the on-screen button, Back,
Escape or Start. Tap the tilt meter at the bottom of the screen, or use the
pause menu, to make your current grip the neutral pose. Settings holds control
mode, tilt sensitivity for the display you are on, climb inversion, sound,
haptics and reduced motion.

## Screenshots

All screenshots are real frames captured from an Android 16 foldable
**emulator**, not from a Galaxy Z Flip. The cover-display images are a
simulation: the emulator display was overridden to 1048 x 948. Later sectors
were reached by loading a prepared save file, with upgrades already bought.

### Sectors

| Ember Coast | Violet Ridge | Ion City |
| --- | --- | --- |
| ![Ember Coast](docs/screenshots/ember.jpg) | ![Violet Ridge](docs/screenshots/violet.jpg) | ![Ion City](docs/screenshots/ion.jpg) |
| **Midnight** (wave 10+) | **Dawn** (wave 13+) | **Storm** (wave 16+) |
| ![Ember Coast at midnight](docs/screenshots/midnight.jpg) | ![Violet Ridge at dawn](docs/screenshots/dawn.jpg) | ![Ion City in a storm](docs/screenshots/storm.jpg) |

### Warnings and transitions

| Hangar forecast | Gunship warning | Gunship | Entering a sector |
| --- | --- | --- | --- |
| ![Hangar](docs/screenshots/hangar.jpg) | ![Warning](docs/screenshots/warning.jpg) | ![Gunship](docs/screenshots/gunship.jpg) | ![Entering](docs/screenshots/entering.jpg) |

### Cover display (simulated)

| Menu with a saved run | Hangar | Gameplay |
| --- | --- | --- |
| ![Cover menu](docs/screenshots/cover-menu.jpg) | ![Cover hangar](docs/screenshots/cover-hangar.jpg) | ![Cover gameplay](docs/screenshots/cover-gameplay.jpg) |

### Before and after

| | M1 (0.1.0) | M2 (0.2.0) |
| --- | --- | --- |
| Gameplay | ![M1 gameplay](docs/screenshots/m1/gameplay.jpg) | ![M2 gameplay](docs/screenshots/ember.jpg) |
| Main menu | ![M1 menu](docs/screenshots/m1/menu.jpg) | ![M2 menu](docs/screenshots/menu.jpg) |
| Hangar | ![M1 hangar](docs/screenshots/m1/hangar.jpg) | ![M2 hangar](docs/screenshots/hangar.jpg) |

Settings (apart from the per-display tilt row), game over and tabletop mode
look as they did in M1; their M1
captures are in [docs/screenshots/m1](docs/screenshots/m1).

## Building

Requirements: JDK 17 and the Android SDK (platform 36, build-tools 36). Point
`ANDROID_HOME` at the SDK or create `local.properties` with `sdk.dir=...`.

```
./gradlew assembleDebug        # build
./gradlew testDebugUnitTest    # unit tests
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. On Windows
use `gradlew.bat`. The build uses the Android Gradle Plugin 8.11.1 and Kotlin
2.2.0. The application has no library dependencies; JUnit is used for tests
only. Minimum Android version: 13 (API 33).

Debug builds are signed with the local debug key. No release signing
configuration or key is part of this repository.

## Validation

Three levels, kept apart on purpose:

| Level | What it covers |
| --- | --- |
| **Automated** (22 unit tests) | Tilt mathematics for every screen orientation on both display faces; the cover profile pinned to the M1 mapping; save round-trip and rejection of damaged saves; frame-rate independence; wave, damage, bonus and upgrade rules |
| **Emulator** (Android 16 foldable) | Build and launch; every screenshot above; CONTINUE after the process was force-stopped; all six sector looks; cover-size layout |
| **Galaxy Z Flip8** | M1 only ([record](docs/ACCEPTANCE.md)). **Nothing in M2 has been tested on a device.** |

## Known limitations

Not checked on a physical device for M2:

- Whether main-display tilt feels better, and that the cover display feels
  the same as in M1.
- Frame rate and battery use of the richer backdrops; they were only seen
  running on an emulator.
- How the new sectors, rain and night lamp read on the real panels.
- Continue after an actual phone restart (only a forced stop was exercised).
- Touch controls, tabletop mode and haptics remain unevaluated on hardware.
- The cover display's real cutout and rounded-corner insets.

By design in this milestone:

- A run is saved between waves. If the app is killed mid-wave, CONTINUE
  returns to the hangar before that wave; the wave in progress is lost.
- One saved run at a time. Starting a new game discards it (after a second
  tap); ending a run from the pause menu or losing it also removes it.
- Half-folding the phone (hinge roughly 60-150 degrees) switches to portrait
  tabletop mode, so holding it bent that far in landscape pillarboxes the game.
- The fold is assumed to be at the middle of the display.
- Upgrades last for one run.

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE)
for attribution of the original RotorTerror source.
