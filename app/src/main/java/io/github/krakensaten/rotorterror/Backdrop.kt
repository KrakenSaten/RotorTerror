/* Procedural sectors: sky, banded sun, lit cloud decks, parallax terrain, water
 * and weather are computed per pixel on the GPU, at native resolution on every
 * display. Each sector has two times of day.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader

class Backdrop {
    private val shader = RuntimeShader(SOURCE)
    private val paint = Paint().apply { this.shader = this@Backdrop.shader }

    // Per look: zenith, horizon sky, glow, sun top, sun bottom.
    // Order: Ember Coast, Violet Ridge, Ion City, then their second time of day.
    private val palette = arrayOf(
        floatArrayOf(.055f, .09f, .20f, .50f, .31f, .43f, .97f, .61f, .49f, 1f, .93f, .68f, 1f, .42f, .50f),
        floatArrayOf(.10f, .07f, .17f, .46f, .25f, .36f, .93f, .52f, .50f, 1f, .80f, .62f, .94f, .36f, .48f),
        floatArrayOf(.022f, .035f, .12f, .15f, .17f, .40f, .91f, .36f, .62f, 1f, .78f, .82f, .95f, .30f, .62f),
        floatArrayOf(.010f, .022f, .065f, .05f, .12f, .25f, .34f, .52f, .68f, .95f, .97f, 1f, .60f, .72f, .90f),
        floatArrayOf(.10f, .17f, .32f, .56f, .50f, .56f, 1f, .80f, .54f, 1f, .97f, .80f, 1f, .66f, .40f),
        floatArrayOf(.018f, .028f, .045f, .09f, .13f, .18f, .40f, .55f, .62f, .80f, .88f, .92f, .45f, .60f, .70f))

    /** The glow colour of a look, as 0xRRGGBB; the artwork uses it as rim light. */
    fun glow(sector: Int, variant: Int): Int {
        val c = palette[sector % 3 + 3 * (variant % 2)]
        return ((c[6] * 255f).toInt() shl 16) or ((c[7] * 255f).toInt() shl 8) or (c[8] * 255f).toInt()
    }

    fun draw(canvas: Canvas, w: Float, h: Float, time: Float, distance: Float, sector: Int, variant: Int, flash: Float, title: Boolean) {
        val c = palette[sector % 3 + 3 * (variant % 2)]
        shader.setFloatUniform("iRes", w, h)
        shader.setFloatUniform("iTime", time % 600f)
        shader.setFloatUniform("iDist", distance % 60000f)
        shader.setFloatUniform("iZone", (sector % 3).toFloat())
        shader.setFloatUniform("iNight", (variant % 2).toFloat())
        shader.setFloatUniform("cTop", c[0], c[1], c[2])
        shader.setFloatUniform("cSky", c[3], c[4], c[5])
        shader.setFloatUniform("cGlow", c[6], c[7], c[8])
        shader.setFloatUniform("cSunA", c[9], c[10], c[11])
        shader.setFloatUniform("cSunB", c[12], c[13], c[14])
        shader.setFloatUniform("iFlash", flash.coerceIn(0f, 1f))
        shader.setFloatUniform("iTitle", if (title) 1f else 0f)
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    companion object {
        private const val SOURCE = """
uniform float2 iRes;
uniform float iTime;
uniform float iDist;
uniform float iZone;
uniform float iNight;
uniform float iFlash;
uniform float iTitle;
uniform float3 cTop;
uniform float3 cSky;
uniform float3 cGlow;
uniform float3 cSunA;
uniform float3 cSunB;

// Hashes without sine: a sine hash amplifies last-bit differences, so the same
// lattice point reached from two neighbouring cells can disagree and the noise
// shows its grid as hard-edged blocks.
float hash1(float n) {
    float p = fract(n * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}
float hash2(float2 v) {
    float3 p = fract(float3(v.x, v.y, v.x) * 0.1031);
    p += dot(p, float3(p.y, p.z, p.x) + 33.33);
    return fract((p.x + p.y) * p.z);
}
float vnoise(float2 p) {
    float2 i = floor(p); float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i), hash2(i + float2(1.0, 0.0)), f.x),
               mix(hash2(i + float2(0.0, 1.0)), hash2(i + float2(1.0, 1.0)), f.x), f.y);
}
float fbm(float2 p) {
    float a = 0.5; float s = 0.0;
    for (int i = 0; i < 3; i++) {
        s += a * vnoise(p);
        p = float2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6) + float2(17.0, 9.0);
        a *= 0.5;
    }
    return s;
}
float n1(float x) {
    float i = floor(x); float f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(hash1(i), hash1(i + 1.0), f);
}
float ridge(float x) {
    float a = 1.0 - abs(2.0 * n1(x) - 1.0);
    return a * 0.62 + n1(x * 2.7 + 3.0) * 0.26 + n1(x * 7.3 + 9.0) * 0.12;
}
// Flat-topped tablelands with steep walls.
float mesa(float x) {
    float h = n1(x) * 0.7 + n1(x * 2.3 + 5.0) * 0.3;
    float q = floor(h * 3.0 + 0.5) / 3.0;
    return mix(h, q, 0.8) + n1(x * 9.0) * 0.025;
}

half4 main(float2 fc) {
    float2 uv = fc / iRes;
    float hz = 0.70;
    float ws = hz + 0.10;
    float xs = fc.x / iRes.y;
    float t = clamp(uv.y / hz, 0.0, 1.0);
    float canyon = step(0.5, iZone) * step(iZone, 1.5);
    float city = step(1.5, iZone);
    float storm = city * iNight;
    float3 col = mix(cTop, cSky, pow(t, 1.3));
    float3 fog = mix(cSky, cGlow, 0.55);
    float3 deep = float3(0.045, 0.085, 0.15);

    // Each sector hangs its sun differently.
    float2 sc = float2(iRes.x * mix(0.74, 0.70, iTitle), iRes.y * (hz - mix(0.17, 0.21, iTitle)));
    float sr = iRes.y * mix(0.15, 0.21, iTitle);
    if (canyon > 0.5) { sc = float2(iRes.x * 0.60, iRes.y * (hz - 0.10)); sr *= 1.28; }
    if (city > 0.5) { sc = float2(iRes.x * 0.82, iRes.y * (hz - 0.27)); sr *= 0.70; }

    float bolt = 0.0;
    if (storm > 0.5) {
        float k = iTime * 0.55;
        bolt = step(0.80, hash1(floor(k))) * exp(-fract(k) * 9.0) * (0.6 + 0.4 * sin(iTime * 70.0));
    }

    if (uv.y < ws) {
        float gl = smoothstep(hz - 0.30, hz, uv.y);
        col = mix(col, cGlow, gl * gl * 0.9);

        float2 sp = fc / iRes.y * 70.0;
        float2 si = floor(sp);
        float sh = hash2(si);
        float2 sf = fract(sp) - 0.5 - (float2(hash2(si + 3.1), hash2(si + 7.7)) - 0.5) * 0.6;
        float star = step(mix(0.955, 0.925, iNight * (1.0 - canyon)), sh) * smoothstep(0.16, 0.0, length(sf)) * (0.55 + 0.45 * sin(iTime * 2.0 + sh * 40.0));
        col += star * (1.0 - t) * (1.0 - t) * float3(0.9, 0.92, 1.0) * (1.0 - storm);

        // Banded sun (a moon at midnight) with a halo and slow rays.
        float d = length(fc - sc);
        float rays = 0.5 + 0.5 * n1(atan(fc.y - sc.y, fc.x - sc.x) * 9.0 + iTime * 0.04);
        col += cGlow * (0.40 + 0.18 * rays) * exp(-d / (sr * 1.5)) * (1.0 - storm * 0.85);
        float sy = (fc.y - (sc.y - sr)) / (2.0 * sr);
        float bandPos = fract((fc.y - sc.y) / (sr * 0.19) - iTime * 0.12);
        float band = step(0.5, sy) * step(mix(0.82, 0.38, clamp((sy - 0.5) * 2.0, 0.0, 1.0)), bandPos);
        float3 sunCol = mix(cSunA, cSunB, clamp(sy, 0.0, 1.0));
        col = mix(col, sunCol, smoothstep(sr + 0.8, sr - 0.8, d) * (1.0 - band) * (1.0 - storm));

        // High cirrus, then a cumulus deck lit from underneath by the low sun.
        float ci = vnoise(float2(xs * 1.1 + iDist * 0.0006, uv.y * 26.0 + xs * 2.0));
        col = mix(col, mix(cSky, cGlow, 0.75), smoothstep(0.62, 0.95, ci) * 0.20 * smoothstep(0.0, 0.1, uv.y) * smoothstep(hz - 0.1, hz - 0.4, uv.y));
        float2 cp = float2(xs * 1.5 + iDist * 0.0011 + iTime * 0.008, uv.y * 8.0 + xs * 0.3);
        float c0 = fbm(cp);
        float c1 = fbm(cp + float2(0.0, 0.24));
        float thresh = mix(0.42, 0.26, storm);
        float deck = smoothstep(thresh, thresh + 0.36, c0) * smoothstep(hz, hz - 0.5, uv.y) * smoothstep(0.0, 0.18, uv.y);
        float under = clamp((c0 - c1) * 3.2 + 0.45, 0.0, 1.0);
        float3 cloud = mix(mix(cTop, cSky, 0.65), mix(cSky, cGlow, 0.88) + 0.05, under) + bolt * 0.55;
        col = mix(col, cloud, deck * mix(0.62, 0.9, storm));
        col += bolt * 0.10;

        // Fast, faint wisps close to the camera add depth without hiding anything.
        float wisp = vnoise(float2(xs * 0.9 + iDist * 0.006, uv.y * 7.0)) * vnoise(float2(xs * 2.3 + iDist * 0.006, uv.y * 13.0 + 4.0));
        col = mix(col, fog, smoothstep(0.30, 0.62, wisp) * 0.16 * smoothstep(0.30, 0.0, uv.y));

        // The farthest range is almost air.
        if (city < 0.5) {
            float fx = (fc.x + iDist * 0.035) / iRes.y;
            float ftop = hz + 0.01 - ridge(fx * 1.1 + 77.0) * 0.15 - mesa(fx * 0.7 + 19.0) * 0.10 * canyon;
            if (uv.y > ftop) col = mix(col, mix(cSky, cGlow, 0.42), 0.5);
        } else {
            // Searchlights sweep above the city.
            for (int i = 0; i < 2; i++) {
                float fi = float(i);
                float2 o = float2(iRes.x * (0.20 + 0.42 * fi), iRes.y * hz);
                float a = -1.5708 + 0.55 * sin(iTime * (0.33 + 0.11 * fi) + fi * 2.1);
                float2 dir = float2(cos(a), sin(a));
                float2 v = fc - o;
                float along = dot(v, dir);
                float perp = abs(v.x * dir.y - v.y * dir.x);
                float beam = smoothstep(along * 0.05 + 2.5, 0.0, perp) * step(0.0, along) * exp(-along / (iRes.y * 0.5));
                col += float3(0.55, 0.80, 0.90) * beam * 0.11;
            }
        }

        for (int L = 0; L < 3; L++) {
            float l = float(L);
            float speed = 0.09 + 0.15 * l + 0.07 * l * l;
            float base = hz + 0.012 + l * 0.04;
            float amp = 0.24 - l * 0.05;
            float xw = (fc.x + iDist * speed) / iRes.y;
            float3 lc = mix(cSky, deep, 0.42 + 0.26 * l);
            if (city > 0.5 || (iZone < 0.5 && L == 2)) {
                // Skyline: towers, lit windows, beacons. Ember Coast keeps a harbour front.
                float bx = xw * (4.5 + l * 2.2) + l * 13.0;
                float ci2 = floor(bx); float cf = fract(bx);
                float hh = (0.22 + 0.78 * hash1(ci2 + l * 57.0)) * amp * (city > 0.5 ? 1.55 : 0.5);
                float top = base - hh;
                float inside = step(0.07, cf) * step(cf, 0.93) * step(top, uv.y);
                float mast = step(0.75, hash1(ci2 + 9.0)) * step(abs(cf - 0.5), 0.012) * step(top - 0.045, uv.y);
                if (inside + mast > 0.0) {
                    float3 bc = lc * (0.72 + 0.28 * smoothstep(0.07, 0.6, cf));
                    float2 wc = float2(cf * 7.0, (uv.y - top) * (70.0 + l * 20.0));
                    float2 wi = floor(wc); float2 wf = fract(wc);
                    float lit = step(0.6 + 0.12 * city, hash2(wi + ci2 * 13.0 + l * 5.0));
                    float win = lit * step(0.25, wf.x) * step(wf.x, 0.75) * step(0.3, wf.y) * step(wf.y, 0.72) * inside;
                    float3 wcol = mix(float3(1.0, 0.76, 0.48), float3(0.45, 0.95, 0.9), step(0.72, hash1(ci2 * 3.0 + wi.y)));
                    bc += wcol * win * (0.35 + 0.3 * l) * (1.0 - 0.3 * city);
                    // A few towers carry a lit crown.
                    float crown = step(0.78, hash1(ci2 + 21.0 + l)) * inside * step(uv.y, top + 0.012) * city;
                    bc += mix(cGlow, float3(0.5, 0.9, 0.95), hash1(ci2 + 4.0)) * crown * 0.8;
                    bc += cGlow * 0.22 * smoothstep(0.012, 0.0, uv.y - top) * inside;
                    bc += bolt * 0.12;
                    float beacon = mast * smoothstep(0.012, 0.0, abs(uv.y - (top - 0.045))) * (0.5 + 0.5 * sin(iTime * 3.0 + ci2));
                    col = mix(bc, fog, 0.10 * (2.0 - l) + 0.22 * smoothstep(top, base + 0.04, uv.y) * (1.0 - l * 0.3)) + float3(1.0, 0.45, 0.4) * beacon;
                }
            } else if (canyon > 0.5) {
                float hgt = mesa(xw * (1.3 + l * 0.8) + l * 31.7) * amp * 1.15;
                float top = base - hgt;
                if (uv.y > top) {
                    float depth = uv.y - top;
                    // Sediment bands follow the land, darker and redder with depth.
                    float strata = step(0.5, fract(depth * (52.0 + l * 14.0) + n1(xw * 5.0) * 0.6));
                    float3 mc = mix(lc, lc * float3(1.25, 0.92, 0.86), 0.5) * (0.84 + 0.16 * strata);
                    mc *= 0.9 + 0.1 * step(0.5, fract(xw * (9.0 + l * 4.0) + n1(xw * 3.0)));
                    mc += cGlow * 0.34 * smoothstep(0.014, 0.0, depth);
                    col = mix(mc, fog, (0.30 - 0.1 * l) * smoothstep(0.0, 0.12, depth) + 0.08 * (2.0 - l) + 0.25 * smoothstep(top, base + 0.04, uv.y) * (1.0 - l * 0.3));
                }
            } else {
                float hgt = ridge(xw * (1.5 + l * 0.9) + l * 31.7) * amp;
                float top = base - hgt;
                if (uv.y > top) {
                    float depth = uv.y - top;
                    float3 mc = lc * (0.86 + 0.1 * n1(xw * 40.0 + uv.y * 90.0));
                    mc += cGlow * 0.28 * smoothstep(0.018, 0.0, depth);
                    // Valley mist gathers at the foot of each range.
                    col = mix(mc, fog, (0.30 - 0.1 * l) * smoothstep(0.0, 0.12, depth) + 0.08 * (2.0 - l) + 0.30 * smoothstep(top + 0.02, base + 0.03, uv.y));
                }
            }
        }
    }

    if (uv.y >= ws) {
        float dz = (uv.y - ws) / (1.0 - ws);
        if (canyon > 0.5) {
            // Violet Ridge: a dry canyon of terraced rock.
            col = mix(float3(0.30, 0.25, 0.34), float3(0.10, 0.13, 0.21), dz);
            col = mix(col, cSky, 0.25);
            for (int L = 0; L < 3; L++) {
                float l = float(L);
                float xw = (fc.x + iDist * (0.45 + 0.22 * l)) / iRes.y;
                float base = ws + 0.035 + l * (1.0 - ws) * 0.30;
                float top = base - mesa(xw * (2.6 - l * 0.4) + l * 71.0) * 0.075;
                if (uv.y > top) {
                    float depth = uv.y - top;
                    float3 rc = mix(mix(float3(0.36, 0.25, 0.32), cSky, 0.25), float3(0.12, 0.13, 0.21), l * 0.5);
                    rc *= 0.93 + 0.07 * step(0.5, fract(depth * 46.0 + n1(xw * 9.0) * 0.8));
                    rc += cGlow * 0.32 * smoothstep(0.012, 0.0, depth);
                    col = rc;
                }
            }
        } else {
            float3 wc = mix(mix(cSky, float3(0.14, 0.26, 0.34), 0.62), float3(0.03, 0.09, 0.15), pow(dz, 0.7));
            float sx = (fc.x - sc.x) / iRes.y;
            float px = (fc.x + iDist * (0.35 + dz * 0.65)) / iRes.y;
            float wave = vnoise(float2(px * 9.0 / (0.22 + dz), dz * 26.0 / (0.16 + dz) - iTime * 0.9));
            float glint = smoothstep(0.60, 0.92, wave);
            float refl = exp(-sx * sx / (0.003 + dz * 0.035)) * (1.0 - storm);
            col = wc + cGlow * (glint * 0.16 + refl * (0.22 + 0.78 * glint) * (1.0 - dz * 0.55));
            // Shore lights smear into long reflections, broken by the swell.
            float rx = (fc.x + iDist * 0.67) / iRes.y * 8.9 + 26.0;
            float column = floor(rx * 7.0);
            float lamp = step(0.62, hash1(column + 3.0)) * (0.35 + 0.65 * wave) * exp(-dz * (city > 0.5 ? 3.5 : 7.0));
            col += mix(float3(1.0, 0.76, 0.48), float3(0.45, 0.95, 0.9), step(0.72, hash1(column * 3.0))) * lamp * (city > 0.5 ? 0.16 : 0.08);
            col += float3(1.0, 0.85, 0.65) * iFlash * (0.05 + 0.25 * glint) * (1.0 - dz * 0.5);
            col += bolt * (0.04 + 0.2 * glint);
        }
        // Mist lies where the land meets the surface.
        float mist = vnoise(float2(xs * 2.2 + iDist * 0.002, iTime * 0.05 + 3.0));
        col = mix(col, fog, smoothstep(0.10, 0.0, dz) * (0.30 + 0.30 * mist) * (1.0 - 0.3 * city));
    }

    // Weather.
    if (city > 0.5) {
        float2 rp = float2(fc.x + fc.y * 0.24 + iDist * 0.5, fc.y - iTime * 760.0);
        float2 rq = rp / float2(4.5, 44.0);
        float2 rf = fract(rq);
        float drop = step(mix(0.93, 0.86, iNight), hash2(floor(rq))) * step(rf.x, 0.2) * smoothstep(0.0, 0.25, rf.y);
        col += float3(0.60, 0.75, 0.90) * drop * mix(0.09, 0.16, iNight);
    } else if (canyon > 0.5) {
        float2 dp = float2(fc.x + iDist * 1.5 + iTime * 130.0, fc.y + sin(fc.x * 0.012 + iTime) * 5.0);
        float2 dq = dp / float2(64.0, 6.0);
        float2 df = fract(dq);
        float mote = step(0.94, hash2(floor(dq))) * smoothstep(0.0, 0.2, df.x) * smoothstep(1.0, 0.5, df.x) * step(df.y, 0.22);
        col += cGlow * mote * 0.07;
    }

    float2 q = uv - 0.5;
    col *= 1.0 - 0.42 * dot(q, q);
    col += float3(1.0, 0.82, 0.62) * iFlash * 0.10;
    col += (hash2(fc + fract(iTime) * 61.0) - 0.5) * (1.5 / 255.0);
    return half4(clamp(col, 0.0, 1.0), 1.0);
}
"""
    }
}
