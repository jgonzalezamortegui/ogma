package app.ogma.core.designsystem

import org.intellij.lang.annotations.Language

@Language("AGSL")
private const val NOISE = """
float hash(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), f.x),
               mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), f.x), f.y);
}
float2 turn(float2 p) { return float2(1.6 * p.x - 1.2 * p.y, 1.2 * p.x + 1.6 * p.y); }
float smoke(float2 p) {
    float v = 0.5 * noise(p);
    p = turn(p); v += 0.25 * noise(p);
    p = turn(p); v += 0.125 * noise(p);
    p = turn(p); v += 0.0625 * noise(p);
    return v;
}
"""

/** The mist behind everything. Soft enough to be painted small and enlarged. heat goes from rest (green) to recording (ember). */
@Language("AGSL")
internal const val MIST_SHADER = """
uniform float2 size;
uniform float time;
uniform float heat;
$NOISE
half4 main(float2 coord) {
    float2 uv = coord / size.x;
    float mist = smoke(uv * 2.4 + float2(time * 0.03, -time * 0.02) + noise(uv * 3.0 + time * 0.04) * 0.9);
    float3 lit = mix(float3(0.035, 0.115, 0.108), float3(0.11, 0.05, 0.035), heat);
    float3 color = mix(float3(0.016, 0.034, 0.036), lit, smoothstep(0.35, 0.85, mist));
    return half4(half3(color), 1.0);
}
"""

/**
 * The living orb and its glow, to lay over the mist. Ported from design/ogma-prototype.html.
 *
 * orb = center.xy and radius in pixels, amp = voice level 0..1, heat as in the mist.
 */
@Language("AGSL")
internal const val ORB_SHADER = """
uniform float3 orb;
uniform float time;
uniform float amp;
uniform float heat;
$NOISE
half4 main(float2 coord) {
    float2 p = (coord - orb.xy) / orb.z;
    p.y = -p.y;
    float d = length(p);
    float3 tint = mix(float3(0.25, 0.80, 0.68), float3(1.0, 0.42, 0.20), heat);
    float3 light = mix(float3(0.86, 1.0, 0.93), float3(1.0, 0.9, 0.72), heat);

    // Only pixels near the orb pay for its interior.
    float s = d;
    if (d < 1.7) {
        float2 dir = p / max(d, 0.001);
        float wobble = smoke(dir * 1.5 + float2(time * 0.28, -time * 0.2) + 7.0) - 0.47;
        s = d / (1.0 + wobble * (0.16 + 0.75 * amp) + amp * 0.07);
    }
    float3 color = tint * exp(-max(s - 1.0, 0.0) * 3.4) * (0.22 + amp * 0.5);
    float cover = 0.0;
    if (s < 1.02) {
        float2 k = float2(smoke(p * 1.4 + time * 0.16), smoke(p * 1.4 - time * 0.13 + 5.0));
        float f = smoke(p * 1.7 + k * 2.6);
        float thread = pow(clamp(1.0 - abs(2.0 * f - 1.0), 0.0, 1.0), 9.0);
        float2 g = p - float2(-0.3, 0.42);
        float3 inner = tint * (0.10 + 0.55 * f * f)
            + tint * thread * 0.55
            + light * thread * thread * thread * 0.55 * (0.6 + amp)
            + tint * pow(clamp(s, 0.0, 1.0), 6.0) * 0.7
            + light * exp(-dot(g, g) * 9.0) * 0.16;
        cover = 1.0 - smoothstep(0.985, 1.015, s);
        color = mix(color, inner, cover);
    }
    // Light covers what is behind it only as much as it is bright.
    color = min(color, 1.0);
    return half4(half3(color), half(max(cover, max(color.r, max(color.g, color.b)))));
}
"""

/** A hole burnt into the page: night inside, a scorched and uneven edge around it. */
@Language("AGSL")
internal const val NIGHT_SHADER = """
uniform float2 size;
uniform float unit;
uniform float grown;
$NOISE
half4 main(float2 coord) {
    float2 p = coord / unit;
    float2 half_ = size / unit * 0.5;
    float2 q = abs(p - half_) - half_ + 20.0;
    float edge = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 20.0;
    edge += (smoke(p * 0.11) - 0.47) * 17.0 + (1.0 - grown) * 34.0;
    float hole = 1.0 - smoothstep(-5.0, 3.0, edge);
    float scorch = (1.0 - smoothstep(-2.0, 11.0, edge)) * 0.5;
    float3 color = mix(float3(0.17, 0.08, 0.03), float3(0.022, 0.045, 0.045), hole);
    float cover = max(hole * 0.97, scorch) * smoothstep(0.0, 0.25, grown);
    return half4(half3(color * cover), half(cover));
}
"""

/**
 * The old page, its torn edge, the scribe's pricked margin and the light behind it, all in one pass.
 * Lengths are in dp. moved is how far the page has scrolled, in pixels.
 */
@Language("AGSL")
internal const val PAGE_SHADER = """
uniform shader skin;
uniform float2 size;
uniform float unit;
uniform float moved;
uniform float scale;
uniform float3 light;

half4 main(float2 coord) {
    float2 place = coord - float2(0.0, moved);
    float2 p = place / unit;
    float width = size.x / unit;
    float nick = (mod(p.y, 640.0) - 420.0) / 12.0;
    float left = 9.0 + 2.2 * sin(p.y / 61.0) + 1.4 * sin(p.y / 23.0 + 1.0) + 0.7 * sin(p.y / 7.3);
    float right = 9.0 + 2.4 * sin(p.y / 71.0 + 2.0) + 1.3 * sin(p.y / 19.0) + 0.7 * sin(p.y / 6.1 + 1.0) + 8.0 * exp(-nick * nick);
    float top = 3.0 + 1.6 * sin(p.x / 37.0) + 0.9 * sin(p.x / 11.0 + 2.0);
    float inside = min(min(p.x - left, width - right - p.x), p.y - top);
    float cover = smoothstep(-0.3, 0.3, inside);
    float leak = 0.24 * exp(min(inside, 0.0) * 0.34) * (1.0 - cover);
    if (cover == 0.0) return half4(half3(light * leak), half(leak));

    float3 burnt = float3(0.29, 0.169, 0.071);
    float3 page = skin.eval(place / scale).rgb;
    page = mix(page, burnt, 0.75 * clamp(1.0 - min(p.x, width - p.x) / 30.0, 0.0, 1.0));
    page = mix(page, burnt, 0.6 * clamp(1.0 - p.y / 26.0, 0.0, 1.0));
    float row = floor(p.y / 27.0);
    float2 hole = float2(width - 17.0 + sin(row * 5.3), (row + 0.5) * 27.0);
    page = mix(page, burnt, 0.8 * (1.0 - smoothstep(0.8, 1.4, distance(p, hole))));
    page = mix(page, burnt, 0.65 * (1.0 - smoothstep(0.3, 1.3, inside)));
    return half4(half3(page * cover + light * leak), half(cover + leak));
}
"""
