#version 300 es
// Rain, snow and splashes without a vertex buffer: every drop is worked out from its own number.
precision highp float;
uniform sampler2D night, lightsA;
uniform float t, day, snow, wind;
uniform int kind;          // 0 falling, 1 splashes on the deck
out vec2 q; out vec4 tint;

float h(float n) { return fract(sin(n * 12.9898) * 43758.5453); }

void main() {
    vec2 k = vec2(gl_VertexID & 1, gl_VertexID >> 1);
    float n = float(gl_InstanceID) + 1.0, r1 = h(n), r2 = h(n + 311.7), r3 = h(n + 74.3);
    q = k * 2.0 - 1.0;
    vec2 p;
    float a;
    if (kind == 0) {
        float near = pow(r3, 5.0);                                // a few big drops close to the lens
        float len = mix(26.0, 120.0, near), wide = mix(1.3, 3.0, near), v = mix(1.15, 2.7, near) * mix(.85, 1.15, r2);
        if (snow > .5) { v *= .085; len = wide = mix(3.6, 13.0, near); }
        float turn = r2 * 9.0 + t * v, life = fract(turn);
        float x = h(n + floor(turn) * 7.31) * 2200.0 - 140.0, y = life * 1260.0 - 130.0;
        vec2 dir = normalize(vec2(-(.05 + wind), 1.0));
        x += dir.x * (y - 540.0);
        if (snow > .5) x += sin(t * .8 + n) * 26.0;
        p = vec2(x, y) + (snow > .5 ? q * len : dir * q.y * len * .5 + vec2(dir.y, -dir.x) * q.x * wide);
        a = snow > .5 ? mix(.75, .26, near) : mix(.34, .17, near);
    } else {
        float turn = r1 * 5.0 + t * mix(2.4, 3.6, r2), life = fract(turn), g = floor(turn);
        float dd = mix(9.8, 27.0, pow(h(n + g * 3.7), .8));
        vec2 o = vec2(h(n + g * 5.1) * 1920.0, 680.0 + 2.6 * 1493.3 / dd);
        float s = 88.0 / dd * (0.5 + life);
        p = o + vec2(q.x * s, q.y * s * .55 - s * .45);
        a = (1.0 - life) * .38;
        q.y += 3.0 + life;                                        // tells the fragment shader: a splash
    }
    vec2 at = clamp(p / vec2(1920.0, 1080.0), 0.0, 1.0);
    // drops pick up the colour of the light they fall through
    vec3 c = textureLod(night, at, 5.0).rgb, s = textureLod(lightsA, at, 5.0).rgb;
    c = c * 1.1 + s.r * vec3(1.0, .12, .7) + s.g * vec3(1.0, .6, .1) + s.b * vec3(.1, .8, 1.0);
    tint = vec4(mix(c + vec3(.17, .16, .22), vec3(.85, .82, .85), day * .7), a * mix(1.0, .55, day));
    gl_Position = vec4(at * 0.0 + p / vec2(960.0, -540.0) + vec2(-1.0, 1.0), 0.0, 1.0);
}
