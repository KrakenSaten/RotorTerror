# Acceptance record

Physical-device results are recorded here exactly as the project owner
reported them. Nothing is marked accepted unless it was tested on hardware.

## M1 Genesis (v0.1.0) — Samsung Galaxy Z Flip8

Playtested by the project owner. Accepted as a **development milestone**, not
as a fully validated production release.

| Area | Rating |
| --- | --- |
| Graphics | 8 / 10 |
| Motion controls | 7 / 10 |
| Gameplay | 9 / 10 |
| Audio and music | 9 / 10 |
| Cover-display experience | 10 / 10 |
| Overall experience | 9 / 10 |
| Touch controls | Not evaluated |

The player reached wave 11 on the easiest difficulty before stopping
voluntarily.

Observed:

- Cover-display motion controls feel perfect.
- The complete cover-display experience is excellent.
- Unfolding the phone during active gameplay paused the game, preserved the
  run and allowed it to continue on the main display.
- Motion controls on the unfolded main display feel slightly unnatural. The
  cause was not identified during the playtest.
- Graphics are already very good, with room for improvement.
- The different environmental themes are particularly enjoyable.
- Advance warnings before difficult waves are appreciated.
- Gameplay and audio are highly satisfying.

Not covered by this playtest, and therefore not accepted: touch controls,
tabletop (half-folded) mode, keyboard and gamepad input, the Ace and Terror
difficulties, and anything beyond wave 11.

## M2 Evolution (v0.2.0) — Samsung Galaxy Z Flip8

Playtested by the project owner at commit `cb65dbc`. The pull request was
approved and merged on that basis.

Reported:

- The game is enjoyable and the overall implementation is good.

Extended play revealed significant balance problems:

- The game becomes too easy, even on the highest difficulty.
- The player accumulates excessive purchasing resources.
- Most hangar upgrades can be purchased too early.
- Rocket ammunition is too plentiful.
- Later waves should become longer and progressively more challenging.
- The main menu lacks an Exit Game option.

No per-area ratings were given for M2, and the owner did not report on
individual M2 features. This record therefore does **not** establish that
each of them was checked on the device: the main-display tilt profile,
CONTINUE after a real restart, the new sector looks, frame rate and battery
use, touch controls, tabletop mode and haptics remain unconfirmed unless a
later record says otherwise.

The balance problems above are the brief for M3; see
[BALANCE.md](BALANCE.md).

## M3 Endurance (v0.3.0)

Not yet tested on a physical device. The new balance has only been measured
with a scripted pilot in the simulation and looked at on an emulator. See the
README for what each level of validation covers.
