# Changelog

## 0.3.0 — M3 Endurance (unreleased)

A balance milestone. Not yet tested on a physical device; the numbers were
tuned with a scripted pilot in the simulation. Design and before-and-after
tables: [docs/BALANCE.md](docs/BALANCE.md).

### Economy
- Salvage is scarcer and has to be flown for. Not every wreck leaves any,
  strings arrive once per act instead of every five seconds, and salvage
  left adrift at the end of a wave is collected at half value.
- Harder levels pay less: salvage is worth 8 / 7 / 6 on Pilot / Ace / Terror
  and fewer wrecks leave any. In 0.2.0 harder levels paid more.
- The wave bonus starts lower and stops growing at wave 25. A flawless wave
  pays half as much again. Gunship bounties grow with each gunship downed.
- Upgrades have six levels instead of four, priced 120 to 1,000, with
  smaller gains at each step. Everything now costs 8,790 instead of 2,520.
- The cannon's growth is cut: fully upgraded, the main gun does 2.8 times
  its stock damage per second instead of 4.5. The stock cannon is unchanged.
- Repair restores 25 hull points per tap and is priced by level
  (30 / 40 / 50) instead of 65 for any amount.

### Rockets
- One rocket per tap; holding no longer fires a salvo.
- The rack is not refilled between waves. REARM in the hangar loads rockets
  at 12 / 16 / 20 salvage each.
- In-flight reload takes 9 / 14 / 22 seconds per rocket instead of 3.1.
- A rocket pickup loads one rocket instead of the whole rack.
- The ROCKETS upgrade alternates between a new tube and a wider blast.
- An empty rack clicks and flashes when you try to fire.

### Waves and difficulty
- Waves grow from 26 seconds to a minute at wave 25, then ease toward 70.
- Waves are flown in acts: a breath with a salvage string, a build-up, a
  surge. From wave 7 a second theme opens mid-wave; the hangar forecasts it
  and the game announces it.
- Pilot, Ace and Terror differ in salvage, service prices, rocket supply,
  shield recharge delay, spawn pace, enemy armour growth and how early
  veteran enemies appear.
- Veterans at later waves: interceptors that fire twice, magnetic mines,
  turrets that fire fans of three. Each is announced in the hangar on the
  wave it first appears.
- At most 3 / 4 / 5 turrets are on the ground at once.
- Gunships have less armour (460 + 70 per wave, was 520 + 100) because
  upgrades now arrive later, and still arrive just before mid-wave.

### Hangar
- Salvage is labelled, and the score is shown separately.
- Every card always shows its price; when salvage is short it also shows
  how much is missing. A refused purchase shakes and flashes the card and
  the salvage total.
- The fourth bay is split into REPAIR and REARM.
- The forecast adds the wave's length and its second theme.

### Menus
- EXIT GAME on the main menu, on both displays. It stops sensors, audio and
  haptics, finishes the activity and returns to the launcher; the process is
  not killed. The checkpoint, records and settings are kept.
- The pause menu's END RUN is replaced by MAIN MENU. It asks for a second
  tap and says what happens: the checkpoint from the last hangar is kept, so
  CONTINUE flies the interrupted wave again. On wave 1 there is no
  checkpoint yet and the run is lost.

### Saves
- New save format (3) that records the rocket rack. Saves from 0.2.0 are
  still loaded: wave, score, salvage, hull and upgrade levels are kept, the
  rack starts full, and the levels take the new, weaker tables.
- Records and settings are kept. Scores are not comparable between 0.2.0
  and 0.3.0; see docs/BALANCE.md.

### Engineering
- 43 unit tests, including a scripted pilot (`BalanceLab.kt`) that writes
  the balance tables to `app/build/reports/balance.md`.
- Version 0.3.0 (version code 3). Application id and signing unchanged.

## 0.2.0 — M2 Evolution

Playtested and approved by the project owner on a Galaxy Z Flip8, with
balance problems noted for M3; see [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md).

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
