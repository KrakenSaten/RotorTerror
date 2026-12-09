/* Procedural sectors: sky, banded sun, clouds, parallax terrain and water are
 * computed per pixel on the GPU, at native resolution on every display.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader

class Backdrop {
    private val shader = RuntimeShader(SOURCE)
    private val paint = Paint().apply { this.shader = this@Backdrop.shader }

    // Per sector: zenith, horizon sky, glow.
    private val palette = arrayOf(
        floatArrayOf(.055f, .09f, .20f, .50f, .31f, .43f, .97f, .61f, .49f),
        floatArrayOf(.085f, .075f, .18f, .41f, .26f, .41f, .87f, .50f, .60f),
        floatArrayOf(.022f, .035f, .12f, .15f, .17f, .40f, .91f, .36f, .62f))

    fun draw(canvas: Canvas, w: Float, h: Float, time: Float, distance: Float, sector: Int, flash: Float, title: Boolean) {
        val c = palette[sector % 3]
        shader.setFloatUniform("iRes", w, h)
        shader.setFloatUniform("iTime", time % 600f)
        shader.setFloatUniform("iDist", distance % 60000f)
        shader.setFloatUniform("iZone", (sector % 3).toFloat())
        shader.setFloatUniform("cTop", c[0], c[1], c[2])
        shader.setFloatUniform("cSky", c[3], c[4], c[5])
        shader.setFloatUniform("cGlow", c[6], c[7], c[8])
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
uniform float iFlash;
uniform float iTitle;
uniform float3 cTop;
uniform float3 cSky;
uniform float3 cGlow;

float hash1(float n) { return fract(sin(n * 127.1) * 43758.5453); }
float hash2(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
float vnoise(float2 p) {
    float2 i = floor(p); float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i), hash2(i + float2(1.0, 0.0)), f.x),
               mix(hash2(i + float2(0.0, 1.0)), hash2(i + float2(1.0, 1.0)), f.x), f.y);
}
float fbm(float2 p) {
    float a = 0.5; float s = 0.0;
    for (int i = 0; i < 3; i++) { s += a * vnoise(p); p = float2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6) + float2(17.0, 9.0); a *= 0.5; }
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

half4 main(float2 fc) {
    float2 uv = fc / iRes;
    float hz = 0.70;
    float xs = fc.x / iRes.y;
    float t = clamp(uv.y / hz, 0.0, 1.0);
    float3 col = mix(cTop, cSky, pow(t, 1.3));
    float2 sc = float2(iRes.x * mix(0.74, 0.70, iTitle), iRes.y * (hz - mix(0.17, 0.21, iTitle)));
    float ws = hz + 0.10;
    if (uv.y < ws) {
    float gl = smoothstep(hz - 0.30, hz, uv.y);
    col = mix(col, cGlow, gl * gl * 0.9);

    // Stars fade into the glow.
    float2 sp = fc / iRes.y * 70.0;
    float2 si = floor(sp);
    float sh = hash2(si);
    float2 sf = fract(sp) - 0.5 - (float2(hash2(si + 3.1), hash2(si + 7.7)) - 0.5) * 0.6;
    float star = step(0.955, sh) * smoothstep(0.16, 0.0, length(sf)) * (0.55 + 0.45 * sin(iTime * 2.0 + sh * 40.0));
    col += star * (1.0 - t) * (1.0 - t) * float3(0.9, 0.92, 1.0);

    // Banded sun with a soft halo.
    float sr = iRes.y * mix(0.15, 0.21, iTitle);
    float d = length(fc - sc);
    col += cGlow * 0.5 * exp(-d / (sr * 1.5));
    float sy = (fc.y - (sc.y - sr)) / (2.0 * sr);
    float bandW = sr * 0.19;
    float bandPos = fract((fc.y - sc.y) / bandW - iTime * 0.12);
    float band = step(0.5, sy) * step(mix(0.82, 0.38, clamp((sy - 0.5) * 2.0, 0.0, 1.0)), bandPos);
    float3 sunCol = mix(float3(1.0, 0.93, 0.68), float3(1.0, 0.42, 0.50), clamp(sy, 0.0, 1.0));
    col = mix(col, sunCol, smoothstep(sr + 0.8, sr - 0.8, d) * (1.0 - band));

    // Cloud decks drift slower than everything else.
    float cl = fbm(float2(xs * 1.5 + iDist * 0.0011 + iTime * 0.008, uv.y * 8.0 + xs * 0.3));
    float deck = smoothstep(0.40, 0.78, cl) * smoothstep(hz, hz - 0.5, uv.y) * smoothstep(0.0, 0.18, uv.y);
    col = mix(col, mix(cSky, cGlow, 0.6) + 0.05, deck * 0.5);

    float3 deep = float3(0.045, 0.085, 0.15);
    for (int L = 0; L < 3; L++) {
        float l = float(L);
        float speed = 0.09 + 0.15 * l + 0.07 * l * l;
        float base = hz + 0.012 + l * 0.04;
        float amp = 0.24 - l * 0.05;
        float xw = (fc.x + iDist * speed) / iRes.y;
        float3 lc = mix(cSky, deep, 0.42 + 0.26 * l);
        if (iZone > 1.5 || (iZone < 0.5 && L == 2)) {
            // Skyline: towers, lit windows, beacons. Ember Coast keeps a harbour front.
            float bx = xw * (4.5 + l * 2.2) + l * 13.0;
            float ci = floor(bx); float cf = fract(bx);
            float hh = (0.22 + 0.78 * hash1(ci + l * 57.0)) * amp * (iZone > 1.5 ? 1.25 : 0.5);
            float top = base - hh;
            float inside = step(0.07, cf) * step(cf, 0.93) * step(top, uv.y);
            float mast = step(0.75, hash1(ci + 9.0)) * step(abs(cf - 0.5), 0.012) * step(top - 0.045, uv.y);
            if (inside + mast > 0.0 && uv.y < ws) {
                float3 bc = lc * (0.72 + 0.28 * smoothstep(0.07, 0.6, cf));
                float2 wc = float2(cf * 7.0, (uv.y - top) * (70.0 + l * 20.0));
                float2 wi = floor(wc); float2 wf = fract(wc);
                float lit = step(0.6, hash2(wi + ci * 13.0 + l * 5.0));
                float win = lit * step(0.25, wf.x) * step(wf.x, 0.75) * step(0.3, wf.y) * step(wf.y, 0.72) * inside;
                float3 wcol = mix(float3(1.0, 0.76, 0.48), float3(0.45, 0.95, 0.9), step(0.72, hash1(ci * 3.0 + wi.y)));
                bc += wcol * win * (0.35 + 0.3 * l);
                bc += cGlow * 0.22 * smoothstep(0.012, 0.0, uv.y - top) * inside;
                float beacon = mast * smoothstep(0.012, 0.0, abs(uv.y - (top - 0.045))) * (0.5 + 0.5 * sin(iTime * 3.0 + ci));
                col = mix(bc, mix(cSky, cGlow, 0.5), 0.10 * (2.0 - l)) + float3(1.0, 0.45, 0.4) * beacon;
            }
        } else {
            float hgt = ridge(xw * (1.5 + l * 0.9) + l * 31.7) * amp;
            float top = base - hgt;
            if (uv.y > top && uv.y < ws) {
                float depth = uv.y - top;
                float3 mc = lc * (0.86 + 0.1 * n1(xw * 40.0 + uv.y * 90.0));
                mc += cGlow * 0.28 * smoothstep(0.018, 0.0, depth);
                if (iZone > 0.5 && L == 0) mc = mix(mc, float3(0.72, 0.66, 0.78), smoothstep(0.035, 0.0, depth) * step(0.10, hgt));
                col = mix(mc, mix(cSky, cGlow, 0.55), (0.30 - 0.1 * l) * smoothstep(0.0, 0.12, depth) + 0.08 * (2.0 - l));
            }
        }
    }
    }

    if (uv.y >= ws) {
        float dz = (uv.y - ws) / (1.0 - ws);
        if (iZone > 0.5 && iZone < 1.5) {
            // Violet Ridge: a dry canyon of terraced rock.
            col = mix(float3(0.30, 0.25, 0.34), float3(0.10, 0.13, 0.21), dz);
            for (int L = 0; L < 3; L++) {
                float l = float(L);
                float xw = (fc.x + iDist * (0.45 + 0.22 * l)) / iRes.y;
                float base = ws + 0.035 + l * (1.0 - ws) * 0.30;
                float top = base - ridge(xw * (3.2 - l * 0.5) + l * 71.0) * 0.065;
                if (uv.y > top) {
                    float depth = uv.y - top;
                    float3 rc = mix(float3(0.33, 0.26, 0.34), float3(0.12, 0.14, 0.22), l * 0.5);
                    rc *= 0.86 + 0.14 * step(0.5, fract(depth * 46.0 + n1(xw * 9.0) * 0.8));
                    rc += float3(0.79, 0.54, 0.57) * 0.30 * smoothstep(0.012, 0.0, depth);
                    col = rc;
                }
            }
        } else {
            float3 wc = mix(mix(cSky, float3(0.14, 0.26, 0.34), 0.62), float3(0.03, 0.09, 0.15), pow(dz, 0.7));
            float sx = (fc.x - sc.x) / iRes.y;
            float px = (fc.x + iDist * (0.35 + dz * 0.65)) / iRes.y;
            float wave = vnoise(float2(px * 9.0 / (0.22 + dz), dz * 26.0 / (0.16 + dz) - iTime * 0.9));
            float glint = smoothstep(0.60, 0.92, wave);
            float refl = exp(-sx * sx / (0.003 + dz * 0.035));
            col = wc + cGlow * (glint * 0.16 + refl * (0.22 + 0.78 * glint) * (1.0 - dz * 0.55));
            col += mix(cSky, cGlow, 0.5) * 0.10 * smoothstep(0.02, 0.0, dz);
        }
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
