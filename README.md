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
| M2 Evolution | v0.2.0 | Playtested and approved on a Galaxy Z Flip8, with balance problems noted ([record](docs/ACCEPTANCE.md)) |
| M3 Endurance | v0.3.0 | In review. Automated tests and emulator only; physical-device acceptance pending |

Changes are listed in the [changelog](CHANGELOG.md).

## Features

- **Arcade flight.** Automatic forward flight, a self-aiming cannon, a
  limited rack of homing rockets, a rechargeable shield and a combo
  multiplier up to x8.
- **Waves that grow.** 26 seconds at first, a minute by wave 25. Themes
  (patrol, drone swarm, minefield, dart raid, armor column), a second theme
  opening mid-wave from wave 7, and a heavy gunship every third wave.
- **A hangar with decisions.** Salvage buys six levels each of shield,
  cannon and rockets, hull repair and rockets for the rack, and it does not
  stretch to all of them. The hangar forecasts the next wave
  ([balance design](docs/BALANCE.md)).
- **Three sectors, two times of day each.** Ember Coast, Violet Ridge and Ion
  City, then Ember Coast at midnight, Violet Ridge at dawn and Ion City in a
  storm.
- **Three difficulties** with a saved record for each. Pilot is forgiving;
  Ace pays less and charges more; Terror is scarce in salvage and rockets
  and brings veteran enemies early.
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

The cannon fires and aims on its own. Each tap or press launches one rocket.
Pause with the on-screen button, Back,
Escape or Start. Tap the tilt meter at the bottom of the screen, or use the
pause menu, to make your current grip the neutral pose. Settings holds control
mode, tilt sensitivity for the display you are on, climb inversion, sound,
haptics and reduced motion. EXIT GAME on the main menu closes the game;
MAIN MENU in the pause menu leaves a flight and keeps the last checkpoint.

## Screenshots

All screenshots are real frames captured from an Android 16 foldable
**emulator**, not from a Galaxy Z Flip. The cover-display images are a
simulation: the emulator display was overridden to 1048 x 948. Later sectors
were reached by loading a prepared save file, with upgrades already bought.
The sector, warning and gunship images were captured in 0.2.0; those scenes
look the same in 0.3.0. The menu, hangar, pause and cover images are 0.3.0.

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

### M3: hangar, second front, menus

| Hangar: prices, repair and rearm | A purchase refused |
| --- | --- |
| ![Hangar](docs/screenshots/hangar.jpg) | ![Not enough salvage](docs/screenshots/hangar-short.jpg) |
| **A second front opens mid-wave** | **Leaving a flight asks twice** |
| ![Second front](docs/screenshots/second-front.jpg) | ![Pause menu](docs/screenshots/pause-menu.jpg) |

### Cover display (simulated)

| Menu with a saved run and EXIT GAME | Hangar on Terror | Gameplay, rack empty |
| --- | --- | --- |
| ![Cover menu](docs/screenshots/cover-menu.jpg) | ![Cover hangar](docs/screenshots/cover-hangar.jpg) | ![Cover gameplay](docs/screenshots/cover-gameplay.jpg) |

### Before and after

| | M1 (0.1.0) | M2 (0.2.0) | M3 (0.3.0) |
| --- | --- | --- | --- |
| Main menu | ![M1 menu](docs/screenshots/m1/menu.jpg) | ![M2 menu](docs/screenshots/m2/menu.jpg) | ![M3 menu](docs/screenshots/menu.jpg) |
| Hangar | ![M1 hangar](docs/screenshots/m1/hangar.jpg) | ![M2 hangar](docs/screenshots/m2/hangar.jpg) | ![M3 hangar](docs/screenshots/hangar.jpg) |

Settings, game over and tabletop mode look as they did in M1; their M1
captures are in [docs/screenshots/m1](docs/screenshots/m1). The M2 cover
captures are in [docs/screenshots/m2](docs/screenshots/m2).

## Building

Requirements: JDK 17 and the Android SDK (platform 36, build-tools 36). Point
`ANDROID_HOME` at the SDK or create `local.properties` with `sdk.dir=...`.

```
./gradlew assembleDebug        # build
./gradlew testDebugUnitTest    # unit tests
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. On Windows
use `gradlew.bat`. The build uses the Android Gradle Plugin 9.5.3 with its
built-in Kotlin. The application has no library dependencies; JUnit is used for tests
only. Minimum Android version: 13 (API 33).

Debug builds are signed with the local debug key. No release signing
configuration or key is part of this repository.

## Validation

Three levels, kept apart on purpose:

| Level | What it covers |
| --- | --- |
| **Automated** (43 unit tests) | Tilt mathematics for every screen orientation on both display faces; the cover profile pinned to the M1 mapping; save round-trip, rejection of damaged saves and migration of a save written by 0.2.0; frame-rate independence; wave length, acts and gunship timing; prices, repair, rearm and rocket limits; difficulty scaling; the two-tap confirmation; a scripted pilot that checks upgrades cannot all be bought early |
| **Balance lab** (scripted pilot) | Income, purchasing power, upgrade timing, rocket supply, damage taken and survival on all three levels, for 0.2.0 and 0.3.0 ([tables](docs/BALANCE.md)). An estimate of trends, not a playtest |
| **Emulator** (Android 16 foldable) | Build and launch; 0.3.0 installed over 0.2.0 with its save and record kept; the M3 screenshots above; one rocket per tap; refused purchases; MAIN MENU from a paused flight; EXIT GAME returning to the launcher with the process alive, no sensor listeners left and the checkpoint intact; cover-size layout |
| **Galaxy Z Flip8** | M1 and M2 as reported by the owner ([record](docs/ACCEPTANCE.md)). **Nothing in M3 has been tested on a device.** |

## Known limitations

Not checked on a physical device for M3:

- **The balance itself.** How hard each level feels, whether salvage and
  rockets are now scarce enough without being stingy, and whether minute-long
  waves hold up, can only be judged by playing.
- Whether one rocket per tap feels right with tilt controls, and that the
  empty-rack click is noticeable.
- Hangar readability and tap targets on the real cover display, in
  particular the half-height REPAIR and REARM bays.
- EXIT GAME on a Samsung device (launcher return, recents, relaunch).
- Frame rate late in long waves, when more enemies are on screen for longer.

The M2 playtest approved the build as a whole without reporting on each
feature, so these also remain unconfirmed: the main-display tilt profile,
continue after an actual restart, touch controls, tabletop mode, haptics,
and the cover display's real cutout insets.

By design in this milestone:

- A run is saved between waves. If the app is killed mid-wave, CONTINUE
  returns to the hangar before that wave; the wave in progress is lost.
- One saved run at a time. Starting a new game discards it (after a second
  tap); losing the run also removes it. Returning to the main menu from a
  paused flight keeps it, so an interrupted wave can be flown again.
- Once every upgrade is owned (around wave 20 to 25 on Pilot and Ace in the
  balance lab) salvage only buys repairs and rockets, and it accumulates.
- Scores from 0.2.0 and 0.3.0 are not comparable; old records are kept.
- Half-folding the phone (hinge roughly 60-150 degrees) switches to portrait
  tabletop mode, so holding it bent that far in landscape pillarboxes the game.
- The fold is assumed to be at the middle of the display.
- Upgrades last for one run.

## License

Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE)
for attribution of the original RotorTerror source.
