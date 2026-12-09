# Changelog

## 0.2.0 — M2 Evolution (unreleased)

Not yet tested on a physical device.

### Motion controls
- Separate tilt profiles for the main and cover displays. The cover profile
  is unchanged from 0.1.0; the main profile needs less roll and more pitch.
- On the main display the neutral pose is averaged over a short settle
  instead of being sampled during the button press.
- Tilt sensitivity is stored per display.
- Tap the tilt meter to reset the neutral pose without pausing.
- Details: [docs/MOTION-CONTROLS.md](docs/MOTION-CONTROLS.md).

### Continuity
- The run is saved in the hangar after every wave and after every purchase.
- CONTINUE on the main menu resumes a saved run after the app was closed,
  killed or the phone restarted. NEW GAME asks for a second tap before
  discarding a saved run.
- Damaged or incompatible saves are ignored and removed.
- Records and settings from 0.1.0 are kept.

### Visuals
- Each sector has a second time of day on later passes: Ember Coast at
  midnight, Violet Ridge at dawn, Ion City in a storm.
- Violet Ridge is now mesa country with sediment bands and blowing dust; Ion
  City has taller towers, searchlights, rain and reflections on the water.
- Cloud decks lit from below, sun rays, a far haze range, valley mist, shore
  lights reflected in the water, fast foreground wisps.
- Helicopters: blurred rotor sweep with bright tips, pilot, tailplane, sheen,
  underside light from the sector's glow, a nose lamp in night sectors.
- Explosions: flash, burst rays and a second shock ring; softer main ring;
  lit smoke; wreckage splashes into water; contact shadows on the ground.
- Fades between scenes and an "ENTERING" card for a new sector.
- Fixed: cloud noise showed hard-edged blocks on some GPUs.

### Gameplay
- Wave themes from wave 4: drone swarm, minefield, dart raid, armor column.
  Waves 1-2 and every gunship wave are unchanged. Spawn pace is unchanged.
- The hangar forecasts the next wave and how to handle it.
- Flawless bonus: +40 salvage for a wave without hull damage.
- Hangar shows kills, the wave bonus, and what each upgrade changes in
  numbers; a purchase lights its card.
- "NEW RECORD" call-out when the run passes the saved best.

### Engineering
- 22 unit tests: tilt mathematics, save files, simulation.
- Version 0.2.0 (version code 2). Application id unchanged.

## 0.1.0 — M1 Genesis

First playable build. Accepted on a Galaxy Z Flip8 as a development
milestone; see [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md).
