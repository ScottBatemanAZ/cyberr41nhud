#version 300 es
// The city, relit every frame. Each plate is sqrt(linear light / 4). Lights add up, so a sign that
// fades takes its own reflection in the wet deck with it.
precision highp float;
in vec2 uv;
out vec4 frag;

uniform sampler2D night, dayTex, lightsA, lightsB, lightsC, noise;
uniform float day;        // 0 night .. 1 day
uniform float t;          // seconds
uniform float fade;       // the opening fade from black
uniform float rain;       // 0 drizzle .. 1 downpour
uniform float snow;
uniform float flash;      // lightning
uniform vec4 lamps;       // eye, underglow, headlights, neon (day dims it)
uniform vec3 wheels;      // the colour the wheels are on now
uniform float s1[4], s2[8], s3[4];
uniform vec2 sway;        // slow camera drift, in uv
uniform float rough;      // 1 on a full-size surface, 0 when the GPU is struggling: skip the extras

const vec3 SIGN1 = vec3(2.3555, .0712, 1.2886), SIGN2 = vec3(1.9477, .8078, .0591), SIGN3 = vec3(.0357, 1.2739, 1.7616);
const vec3 FLASH = vec3(.889, .869, 1.493), EYE = vec3(.95, .42, 2.45), UNDER = vec3(.98, .16, 3.13), HEAD = vec3(.787, .971, 1.391);

// smoothstep with its edges reversed is undefined in GLSL, and TV drivers do differ
float fall(float a, float b, float x) { return 1.0 - smoothstep(a, b, x); }

vec3 fall(vec3 a, vec3 b, vec3 x) { return 1.0 - smoothstep(a, b, x); }
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }

// One ring per cell of the deck, each on its own clock.
vec2 rings(vec2 q, float seed) {
    vec2 c = floor(q), f = fract(q) - .5;
    float h = hash(c + seed), life = fract(t * (.9 + h * .6) + h * 7.0);
    float h2 = hash(c + floor(t * (.9 + h * .6) + h * 7.0) + seed);
    vec2 d = f - (vec2(h2, fract(h2 * 17.0)) - .5) * .5;
    float r = length(d), w = r - life * .42;
    float on = step(h2, .25 + .75 * rain) * (1.0 - snow);
    return d / max(r, .02) * sin(w * 70.0) * exp(-w * w * 900.0) * (1.0 - life) * on;
}

void main() {
    vec2 px = uv * vec2(1920.0, 1080.0);
    float dist = textureLod(night, uv, 0.0).a;                    // log distance, .3 = 12 m, 1 = sky
    vec2 p = uv + sway * (1.0 - smoothstep(.28, .85, dist));
    float wet = texture(lightsB, p).a;

    vec2 wob = vec2(0.0);
    if (wet > .02) {
        float dd = 2.6 * 1493.3 / max(px.y - 680.0, 60.0);        // metres to this bit of deck
        vec2 q = vec2((px.x - 960.0) / 1493.3 * dd, dd);
        vec2 n = texture(noise, q * .11 + vec2(t * .021, t * .013)).rg + texture(noise, q * .23 - vec2(t * .017, t * .026)).gb - 1.0;
        wob = n * vec2(.0026, .0072);
        if (rough > .5) wob += (rings(q * 1.35, 0.0) + rings(q * 2.1 + 9.3, 3.0)) * vec2(.0034, .0062) * (6.0 / dd + .5);
        wob *= wet;
        // never pull the parapet or the car down into a puddle
        wob *= smoothstep(.0, .5, texture(lightsB, p + wob).a);
    }
    vec2 s = p + wob;

    // the eye looks about, blinks and drops the odd frame
    vec4 b; vec2 e = (px - vec2(1310.0, 167.0)) / vec2(102.0, 137.0);
    vec4 b0 = texture(lightsB, s);
    b = b0;
    float led = 1.0;
    if (max(abs(e.x), abs(e.y)) < 1.0) {
        float beat = floor(t * .37), g = floor(t * 11.0);
        vec2 look = (vec2(hash(vec2(beat, 1.0)), hash(vec2(beat, 2.0))) - .5) * vec2(.016, .012);
        vec2 last = (vec2(hash(vec2(beat - 1.0, 1.0)), hash(vec2(beat - 1.0, 2.0))) - .5) * vec2(.016, .012);
        look = mix(last, look, smoothstep(0.0, .06, fract(t * .37)));
        float inside = fall(.72, 1.0, length(e * vec2(1.0, 1.25)));
        float tear = step(.985, hash(vec2(g, 5.0))) * (hash(vec2(floor(px.y / 9.0), g)) - .5) * .02;
        b.r = texture(lightsB, p + look * inside + vec2(tear, 0.0)).r;
        b.r *= mix(1.0, b.r * 1.5, .75);
        float blink = 1.0 - smoothstep(0.0, .10, abs(fract(t / 7.3) - .5) * 7.3 - .03);
        led = smoothstep(-.02, .10, (1.0 - blink) * 1.15 - abs(e.y - .06) + .02 * (1.0 - blink));
        led *= .86 + .14 * sin(px.y * 2.1) + .16 * exp(-pow(fract(t * .11) * 2.6 - 1.3 - e.y, 2.0) * 90.0);
        led = max(led, .07);
    }

    vec3 c = texture(night, s).rgb; c *= c;
    if (day > .001) { vec3 dc = texture(dayTex, s).rgb; c = mix(c, dc * dc, day); }
    vec4 a = texture(lightsA, s); a *= a; b *= b;

    // which character of its sign lights this pixel: straight above its own reflection
    float y = px.y;
    if (y > 819.0) y = 680.0 - (px.y - 680.0) * 1.28;             // a puddle shows the sign mirrored
    // away from the letters the light is everyone's, so a dead letter leaves no edge on the wall
    vec3 on = fall(vec3(50.0, 16.0, 40.0), vec3(110.0, 60.0, 95.0), abs(px.x - vec3(1520.0, 1640.0, 1762.0)));
    float v1 = (y - 306.0) / 98.0, v2 = (y - 322.0) / 40.0, v3 = (y - 392.0) / 80.0;
    float m1 = (s1[0] + s1[1] + s1[2] + s1[3]) * .25, m3 = (s3[0] + s3[1] + s3[2] + s3[3]) * .25;
    float m2 = (s2[0] + s2[1] + s2[2] + s2[3] + s2[4] + s2[5] + s2[6] + s2[7]) * .125;
    float k1 = mix(m1, mix(s1[int(clamp(v1 - .5, 0.0, 3.0))], s1[int(clamp(v1 + .5, 0.0, 3.0))], smoothstep(.4, .6, fract(v1 + .5))), on.x);
    float k2 = mix(m2, mix(s2[int(clamp(v2 - .5, 0.0, 7.0))], s2[int(clamp(v2 + .5, 0.0, 7.0))], smoothstep(.4, .6, fract(v2 + .5))), on.y);
    float k3 = mix(m3, mix(s3[int(clamp(v3 - .5, 0.0, 3.0))], s3[int(clamp(v3 + .5, 0.0, 3.0))], smoothstep(.4, .6, fract(v3 + .5))), on.z);

    vec3 l = a.r * k1 * SIGN1 + a.g * k2 * SIGN2 + a.b * k3 * SIGN3;
    l = l * lamps.w + b.r * led * lamps.x * EYE + b.g * lamps.y * UNDER + b.b * lamps.z * HEAD + a.a * flash * FLASH;
    vec2 cp = (s * vec2(1920.0, 1080.0) - vec2(600.0, 760.0)) / vec2(960.0, 320.0);   // lights_c covers only the car
    if (min(cp.x, cp.y) > 0.0 && max(cp.x, cp.y) < 1.0) { float w = texture(lightsC, cp).r; l += w * w * wheels; }
    c = (c + l) * 4.0;

    // haze that drifts between the towers, lit by whatever is near it
    if (rough > .5) {
        float far = smoothstep(.52, .84, dist) * (1.0 - step(.995, dist) * .55);
        float f = texture(noise, vec2(uv.x * 1.7 + t * .0046, uv.y * 2.6 + t * .0011)).r * .65
                + texture(noise, vec2(uv.x * 3.9 - t * .0071, uv.y * 5.2)).g * .35;
        f = smoothstep(.36, .74, f) * far * smoothstep(.12, .62, uv.y) * (.30 + .25 * rain + .2 * snow);
        vec3 glow = textureLod(night, uv, 6.0).rgb; glow = mix(glow * glow * 4.0, vec3(.42, .29, .24), day);
        c = mix(c, glow * 1.35 + vec3(.010, .006, .016), f);
    }

    // grade: the same curve as art/plates.py
    c *= mix(1.25, .62, day);
    float lum = dot(c, vec3(.30, .50, .20));
    c += max(lum - 1.2, 0.0) * .16;
    c = clamp(c * (2.51 * c + .03) / (c * (2.43 * c + .59) + .14), 0.0, 1.0);
    c = pow(c, vec3(1.0 / 2.2));
    vec2 v = uv - .5;
    c *= 1.0 - dot(v, v) * .42;
    c += (hash(px + fract(t) * 61.0) - .5) * .018;                // film grain; it also hides 8-bit bands
    frag = vec4(c * fade, 1.0);
}
