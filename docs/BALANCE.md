# Balance design — M3 Endurance (0.3.0)

This document records why the M3 numbers are what they are. Every table of
measurements comes from the balance lab, a scripted pilot flying the
deterministic simulation. **The lab estimates trends. It is not a playtest,
and nothing here has been validated on a device.**

## What was wrong in 0.2.0

The owner's extended play on the Galaxy Z Flip8 found the game too easy even
on Terror, with too much salvage, upgrades bought too early and rockets always
full. The audit of the 0.2.0 rules found the causes:

| Area | 0.2.0 rule | Effect |
| --- | --- | --- |
| Kill salvage | Every kill dropped 8 | Income grew with enemy count, so harder levels paid *more* |
| Salvage strings | 5 pieces every 5.1 s | About 200 a wave for flying straight |
| Leftovers | Collected at full value at wave end | No reason to fly for salvage |
| Wave bonus | 60 + 10 per wave, +40 flawless, no cap | Kept growing forever |
| Upgrades | 4 levels, 90 to 330, 2,520 for everything | Affordable by wave 5 |
| Cannon | Level 4 fired about 8 times the stock damage per second | Outgrew every enemy; nothing reached the player |
| Repair | 65 for any amount of damage | Never a decision |
| Rockets | A rocket rebuilt every 3.1 s (1.7 s upgraded), full rack at every launch, pickups refilled the whole rack | Effectively unlimited |
| Difficulty | Changed speed, pace and damage only | Same economy, and more income, on harder levels |
| Wave length | 26 s, always | Late waves no longer than the first |

Measured with the scripted pilot: every upgrade was owned by wave 5 (Pilot,
Ace) or wave 4 (Terror), and on all three levels it flew 40 waves without
losing a single point of hull.

## Design

**Score and salvage are separate.** Score is the record. Salvage is the only
thing spent, it is named in the hangar, and it is never converted into score.

**Income is earned, and leaner on harder levels.**

| | Pilot | Ace | Terror |
| --- | ---: | ---: | ---: |
| Worth of one piece of salvage | 8 | 7 | 6 |
| Share of wrecks that leave salvage (relative) | 100% | 75% | 55% |
| Pieces in the string that opens each act | 5 | 4 | 3 |
| One kill in N leaves a shield cell or a rocket | 10 | 14 | 20 |

Drones leave salvage about one time in three, mines one in four, darts one in
two; interceptors and turrets always do. The wave bonus is 30 + 6 per wave,
capped at wave 25 and scaled by the level; a flawless wave pays half as much
again. A gunship pays a bounty that grows with each one downed, up to the
tenth. Salvage still adrift when the wave ends is towed in at half value.

**Upgrades have six levels, each dearer and smaller than the last.** Prices
are 120, 210, 340, 520, 740 and 1,000: 2,930 a track, 8,790 for everything
(0.2.0: 2,520).

| Level | 0 | I | II | III | IV | V | VI |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Shield capacity | 100 | 125 | 150 | 170 | 190 | 205 | 220 |
| Cannon damage | 9 | 11 | 12 | 14 | 15 | 17 | 18 |
| Cannon rounds per second | 8.7 | 9.3 | 9.9 | 10.5 | 11.1 | 11.6 | 12.2 |
| Rocket tubes | 3 | 4 | 4 | 5 | 5 | 6 | 6 |
| Warhead | 85 | 105 | 120 | 135 | 150 | 160 | 170 |
| Blast radius | 70 | 70 | 82 | 82 | 94 | 94 | 106 |

The stock cannon is unchanged. Fully upgraded, the main gun now does 2.8
times its stock damage per second (0.2.0: 4.5 times at level 4, about 8 times
with the side barrels). Side barrels still arrive at II and IV, with lighter
rounds.

**Service is priced by what is missing.** Repair restores 25 hull points a
tap for 30 / 40 / 50 salvage (Pilot / Ace / Terror). Rearm loads as many
rockets as are missing and affordable at 12 / 16 / 20 each.

**Rockets are a stock, not a cooldown.**

- One rocket per press. A held trigger no longer empties the rack; an empty
  rack answers with a click and a flashing RKT label.
- The rack is not refilled at launch. What you land with is what you take off
  with, unless you pay to rearm.
- The in-flight fabricator still builds rockets, so nobody is ever locked
  out, but one takes 9 / 14 / 22 s instead of 3.1 s.
- A rocket pickup loads one rocket, not the whole rack.
- A new tube arrives loaded; buying it does not refill the others.

**Waves grow.** 26 s for waves 1 to 3, then about 1.5 s more each wave to 60 s
at wave 25, easing toward 70 s after that.

| Wave | 1-3 | 5 | 10 | 15 | 20 | 25 | 40 | 100 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Seconds | 26 | 29 | 37 | 45 | 52 | 60 | 68 | 70 |

A longer wave is not the same wave stretched. It is flown in acts of roughly
13 seconds (two at first, five from wave 25). Each act opens with a breath
and a string of salvage, builds, and ends in a surge; the last act surges
hardest. From wave 7, every other act is flown against a second theme, which
the hangar forecasts ("ARMOR COLUMN › DRONE SWARM · 37 S") and the game
announces in flight ("SECOND FRONT"). The gunship arrives at 48% of its wave,
as it did at 26 s. The run is still saved in the hangar after every wave.

**The three levels differ in kind, not only in speed.**

| | Pilot | Ace | Terror |
| --- | ---: | ---: | ---: |
| Seconds between spawns, wave 1 → floor | 1.27 → 0.66 | 0.97 → 0.38 | 0.77 → 0.32 |
| Enemy armour growth per wave | 2% | 3% | 3% |
| Enemy speed stops growing at wave | 20 | 25 | 30 |
| Shield recharge starts after | 2.5 s | 2.9 s | 3.3 s |
| Calm between acts | 2.0 s | 1.6 s | 1.2 s |
| Turrets on the ground at once | 3 | 4 | 5 |
| Interceptors fire twice from wave | 14 | 9 | 6 |
| Mines turn magnetic from wave | 23 | 16 | 11 |
| Turrets fire fans of three from wave | 31 | 25 | 19 |

Armour growth is deliberately modest (a wave-20 drone on Terror has 1.6 times
its wave-1 armour) and turrets gain half of it; gunships have their own,
gentler curve (460 + 70 per wave, was 520 + 100) because upgrades now arrive
later. Shot damage, shot speed and contact damage are unchanged from 0.2.0.
Each new enemy habit is announced in the hangar on the wave it first appears.

## Before and after

Scripted pilot, six seeds, hull restored every frame so that the whole
economy is measured. It buys service first, then the cheapest upgrade. "Rack
full" is the share of flight time with every tube loaded.

| Level | Wave | Seconds | | Income | | Banked total | | Upgrades owned | | Rack full | |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| | | 0.2.0 | 0.3.0 | 0.2.0 | 0.3.0 | 0.2.0 | 0.3.0 | 0.2.0 | 0.3.0 | 0.2.0 | 0.3.0 |
| Pilot | 1 | 26 | 26 | 442 | 203 | 442 | 203 | 3.3 / 12 | 1.0 / 18 | 54% | 35% |
| Pilot | 5 | 26 | 29 | 614 | 264 | 2,786 | 1,255 | 12 / 12 | 6.0 / 18 | 90% | 29% |
| Pilot | 10 | 26 | 37 | 629 | 432 | 6,078 | 3,292 | 12 / 12 | 10.2 / 18 | 75% | 8% |
| Pilot | 20 | 26 | 52 | 889 | 726 | 14,379 | 9,645 | 12 / 12 | 17.7 / 18 | 60% | 5% |
| Pilot | 30 | 27 | 65 | 1,099 | 1,147 | 24,383 | 18,921 | 12 / 12 | 18 / 18 | 32% | 5% |
| Ace | 1 | 26 | 26 | 515 | 140 | 515 | 140 | 4.0 / 12 | 0.0 / 18 | 40% | 28% |
| Ace | 5 | 26 | 29 | 678 | 209 | 3,054 | 1,002 | 12 / 12 | 4.2 / 18 | 79% | 16% |
| Ace | 10 | 26 | 37 | 737 | 357 | 6,793 | 2,699 | 12 / 12 | 9.0 / 18 | 51% | 7% |
| Ace | 20 | 26 | 52 | 1,160 | 669 | 17,248 | 8,336 | 12 / 12 | 16.0 / 18 | 29% | 3% |
| Ace | 30 | 27 | 65 | 1,340 | 978 | 30,078 | 16,787 | 12 / 12 | 18 / 18 | 19% | 2% |
| Terror | 1 | 26 | 26 | 621 | 123 | 621 | 123 | 4.7 / 12 | 0.0 / 18 | 26% | 25% |
| Terror | 5 | 26 | 29 | 814 | 166 | 3,614 | 805 | 12 / 12 | 3.0 / 18 | 58% | 11% |
| Terror | 10 | 26 | 37 | 968 | 249 | 8,229 | 2,108 | 12 / 12 | 6.7 / 18 | 24% | 5% |
| Terror | 20 | 26 | 52 | 1,203 | 428 | 20,080 | 6,018 | 12 / 12 | 12.8 / 18 | 29% | 4% |
| Terror | 30 | 27 | 71 | 1,321 | 682 | 33,001 | 11,613 | 12 / 12 | 17.8 / 18 | 27% | 2% |

| | 0.2.0 | 0.3.0 |
| --- | --- | --- |
| Wave at which every upgrade is owned (Pilot / Ace / Terror) | 5 / 5 / 4 | 20 / 23 / 30 |
| Income per second of flight at wave 10 | 24 / 28 / 37 | 12 / 10 / 7 |
| Rockets fired per minute of flight at wave 20 | 20 / 45 / 48 | 18 / 17 / 13 |
| Full repair from 25% hull | 65 | 90 / 120 / 150 |
| Full repair as a share of wave-10 income | 10% / 9% / 7% | 21% / 34% / 60% |
| Hull lost per wave by the pilot at wave 20 | 0 / 0 / 0 | 0 / 0 / 179 |
| Damage absorbed by the shield per wave at wave 20 | not measured | 6 / 102 / 492 |
| Wave on which the pilot is shot down (six runs, cap 40) | never | Pilot never · Ace 28 to 38 · Terror 15 to 19 |

A slower scripted pilot, which re-plans every 0.27 s instead of every 0.13 s,
ends in the same places: Pilot never, Ace 28 to 37, Terror 16 to 19.

### How to read this

- The scripted pilot sees every shot and never tires. It dodges better than a
  person and plans worse: it never saves rockets for a gunship and buys
  whatever is cheapest. A person will take more damage than it does on every
  level, so "never shot down on Pilot" means only that Pilot stays fair.
- The pilot that produced the 0.2.0 column did not yet come down to engage
  turrets, and the 0.2.0 hangar had nothing to rearm. Neither changes the
  0.2.0 conclusion.
- The upgrade timings assume no repairs at all. A player who has to repair
  will own less at every wave than the table shows.
- Pilot's enemies were changed least on purpose: almost the same spawn pace
  as 0.2.0, mild armour, late habits. What makes Pilot harder than before is
  the slower upgrade curve and the rocket stock. Whether that is enough for
  an experienced player is a question for the device, not the lab.
- Armor-column waves are the hardest theme for the scripted pilot on every
  level. An early version of these rules had a cliff there (Terror ended at
  wave 10 every time); capping turrets, slowing their fire and delaying fans
  removed it, but that theme deserves attention in the playtest.

### Known soft spots

- **Late Pilot and Ace runs still bank salvage.** Once all eighteen levels
  are owned (around wave 20 to 25) only service is left to buy, and the
  scripted pilot holds several thousand by wave 30. Terror does not reach
  that point within thirty waves.
- **Records are not comparable across versions.** A 0.3.0 wave is longer and
  holds more enemies, so it scores more than a 0.2.0 wave of the same
  number, while reaching a given wave is harder. Records set in 0.1.0 and
  0.2.0 are kept and shown; they are not reset or rescaled.

## Reproducing

```
./gradlew testDebugUnitTest
```

writes the 0.3.0 tables to `app/build/reports/balance.md`. The 0.2.0 column
was produced by running the same lab (`BalanceLab.kt`) against commit
`cb65dbc`.
