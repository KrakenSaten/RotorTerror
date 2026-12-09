# RotorTerror

A premium offline helicopter arcade game for Android, featuring motion
controls and first-class foldable display support.

RotorTerror for Android is an enhanced edition of RotorTerror, the helicopter
arcade game first written for the Doors handheld environment on the LILYGO
T-Display K230.

![Gameplay on the main display](docs/screenshots/gameplay.jpg)

## Status

Pre-release.

| Milestone | Version | State |
| --- | --- | --- |
| M1 Genesis | v0.1.0 | First playable build. Validated on an emulator only; physical-device acceptance pending |

## Features

- **Arcade flight.** Automatic forward flight, a self-aiming cannon, homing
  rockets, a rechargeable shield and a combo multiplier up to x8.
- **Waves and hangar.** 26-second waves, a heavy gunship every third wave, and
  a hangar between waves for shield, cannon, rocket and repair upgrades.
- **Six enemy types.** Drones, interceptors, mines, turrets, darts and the
  gunship, across three sectors: Ember Coast, Violet Ridge and Ion City.
- **Three difficulties** (Pilot, Ace, Terror) with a saved record for each.
- **Motion controls.** Gravity-relative tilt that takes your grip at take-off
  as neutral, on either display of a foldable.
- **Foldables.** One adaptive layout for the main display, the near-square
  cover display and the half-folded tabletop posture.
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
Escape or Start. The pause menu can reset the tilt neutral; Settings holds
control mode, tilt sensitivity, climb inversion, sound, haptics and reduced
motion.

## Screenshots

All screenshots are real frames captured from an Android 16 foldable
**emulator**, not from a Galaxy Z Flip. The cover-display images are a
simulation: the emulator display was overridden to 1048 x 948.

| Main menu | Settings |
| --- | --- |
| ![Main menu](docs/screenshots/menu.jpg) | ![Settings](docs/screenshots/settings.jpg) |

| Hangar | Game over |
| --- | --- |
| ![Hangar](docs/screenshots/hangar.jpg) | ![Game over](docs/screenshots/gameover.jpg) |

| Cover display, menu (simulated) | Cover display, gameplay (simulated) | Tabletop mode |
| --- | --- | --- |
| ![Cover menu](docs/screenshots/cover-menu.jpg) | ![Cover gameplay](docs/screenshots/cover-gameplay.jpg) | ![Tabletop](docs/screenshots/tabletop.jpg) |

## Building

Requirements: JDK 17 and the Android SDK (platform 36, build-tools 36). Point
`ANDROID_HOME` at the SDK or create `local.properties` with `sdk.dir=...`.

```
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. On Windows
use `gradlew.bat`. The build uses the Android Gradle Plugin 8.11.1 and Kotlin
2.2.0 and has no library dependencies. Minimum Android version: 13 (API 33).

Debug builds are signed with the local debug key. No release signing
configuration or key is part of this repository.

## Known limitations

Validation so far is on an emulator. **None of the following has been checked
on a Galaxy Z Flip8 or any other physical device:**

- Tilt feel, axis direction and sensitivity on the main and cover displays.
- Haptics, and the audio mix and latency.
- Frame rate; 120 Hz is requested but not measured on hardware.
- The cover display's real cutout and rounded-corner insets. HUD and menus
  honour the reported cutout insets; corners are not handled separately.
- Whether the cover display runs the game without enabling it in Samsung's
  Labs or Good Lock MultiStar.

By design in this milestone:

- A run survives display switches, rotation and activity recreation, and
  resumes paused. It does not survive the process being killed; only settings
  and records are stored.
- Half-folding the phone (hinge roughly 60-150 degrees) switches to portrait
  tabletop mode, so holding it bent that far in landscape pillarboxes the game.
- The fold is assumed to be at the middle of the display.
- Upgrades last for one run.

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE)
for attribution of the original RotorTerror source.
