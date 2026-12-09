# Motion controls: M2 findings and changes

M1 feedback from the Galaxy Z Flip8: tilt on the cover display "feels perfect";
tilt on the unfolded main display "feels slightly unnatural", cause unknown.

**Status: analysis and code change only. Nothing here has been felt on a
device. Whether the main-display feel is improved is for device acceptance to
decide.**

## What was reviewed

| Area | Finding |
| --- | --- |
| Sensor axes and display rotation | Correct on both displays. The screen frame is derived from gravity at calibration, so it does not depend on which half holds the sensor or which way the display faces. Now covered by unit tests for every screen-up direction and both normals. |
| Folded versus unfolded posture | No defect. Unfolding pauses and recalibrates (confirmed on the device in M1). |
| Dead zone, curve, smoothing, latency | Identical on both displays in M1 (6 % dead zone, 1.25 exponent, fused gravity sensor, read every frame). Not the difference between the two displays. |
| **Angle-to-screen mapping** | **Likely cause.** See below. |
| **Neutral calibration** | **Possible contributor.** See below. |

## Likely cause: the same angles mean different things on the two displays

M1 used one mapping everywhere: 16° of tilt for full deflection on both axes
(at the default sensitivity). The flight model is also the same everywhere.
But the two displays show very differently shaped views:

| | Cover display | Main display |
| --- | --- | --- |
| View (world units) | 560 × 507 | 864 × 360 |
| Full-speed vertical travel | 0.49 screens / s | 0.69 screens / s |
| Full-speed horizontal travel | 0.38 screens / s | 0.25 screens / s |
| Vertical : horizontal | 1.3 : 1 | 2.8 : 1 |

On the cover display a given tilt moves the gunship about equally far across
the screen in either direction. On the main display the same tilt moves it
nearly three times further vertically than horizontally, measured in screen
heights and widths: pitch feels twitchy and roll feels sluggish. On top of
that, rolling a 17 cm wide unfolded phone moves the hands much further than
pitching it, which makes the sluggish axis the laborious one as well.

## Possible contributor: the neutral pose was sampled during the button press

M1 took the neutral pose from the first sensor sample after TAKE OFF, LAUNCH
or RESUME was tapped. On the folded phone, held in a fist, the tap barely
moves it. On the unfolded phone in landscape, a thumb press on one end tips
the device, and that tipped pose became neutral, leaving a constant drift.

## What changed

1. **Two profiles.** The cover profile is the M1 mapping, bit for bit; a unit
   test pins it to the M1 formula. The main profile uses 78 % of the roll
   range and 125 % of the pitch range (12.5° and 20° at the default
   sensitivity). The flight model is unchanged, so top speeds and dodging are
   the same; only how far you tilt to reach them differs.
2. **Settled neutral on the main display.** The neutral pose is the average
   of the samples from 110 ms to 280 ms after the tap. The cover display
   still calibrates instantly, as in M1.
3. **Independent sensitivity.** Settings shows the sensitivity of the display
   you are on; each display keeps its own value. The M1 setting carries over
   to both.
4. **Re-centre without pausing.** Tap the tilt meter at the bottom of the
   screen to make the current grip neutral. Useful when you shift in your
   seat on a train or bus. (Both displays; the pause-menu option remains.)
5. **Profile switches recalibrate.** Moving between displays already paused
   the game; it now also applies the other profile before play resumes.

Which display is in use: any display other than the default one, or a hinge
angle below 45°, counts as the cover display.

## Public transport

Tilt reads Android's fused gravity sensor, which rejects most short
accelerations, and gravity is unaffected by turning (yaw). Sustained braking
or cornering still leans the gravity estimate and will be felt as drift; the
tilt meter tap is the intended remedy. No automatic re-centring was added,
because it would fight deliberate sustained tilt.

## Not changed

Dead zone, response curve, sensor rate, the flight model, and everything
about the cover profile.

## To check on the device

- Does main-display tilt now feel as natural as the cover display?
- Is the cover display unchanged from M1?
- Are 78 % / 125 % right, or should the split be milder or stronger?
- Is the 0.28 s settle at take-off and resume noticeable?
