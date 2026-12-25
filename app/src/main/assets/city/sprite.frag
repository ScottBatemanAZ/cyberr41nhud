#version 300 es
// Things that move through the city. Each knows how far away it is and hides behind what is nearer.
precision highp float;
in vec2 q, scr;
uniform sampler2D night, lightsB, noise;
uniform int kind;          // 0 flying car, 1 searchlight, 2 steam, 3 beacon
uniform float t, dist, flip, fade, seed, day, gain;
uniform vec3 colour;
out vec4 frag;

float fall(float a, float b, float x) { return 1.0 - smoothstep(a, b, x); }
float glow(vec2 d, float r) { return exp(-dot(d, d) / (r * r)); }

void main() {
    float scene = texture(night, scr).a, k = smoothstep(-.008, .008, scene - dist);
    if (flip > .5) k = texture(lightsB, scr).a * .42;
    if (k < .01) discard;
    vec3 c = vec3(0.0); float a = 0.0;
    if (kind == 0) {
        // q.x > 0 is the nose, in half car lengths; the quad is 5 wide so the lights have room to bleed
        vec2 p = q * vec2(5.0, 2.5);
        float roof = .15 + .17 * smoothstep(-.75, -.15, p.x) * fall(.10, .72, p.x);          // cabin on a flat wedge
        float hull = .15 * fall(.55, 1.05, p.x) + .05;
        roof = max(min(roof, hull + .20), .05) * fall(.8, 1.08, p.x);
        float in_ = fall(.98, 1.04, abs(p.x)) * fall(roof, roof + .05, -p.y) * fall(.13, .18, p.y);
        a = in_ * .92;
        c = mix(vec3(.030, .027, .045), colour * .30 + .10, smoothstep(roof - .10, roof, -p.y)) * in_;   // rim light
        c += vec3(.92, .96, 1.0) * (glow(p - vec2(1.0, .04), .17) * 1.6 + glow((p - vec2(1.9, .10)) * vec2(.40, 1.3), .40) * .55);
        c += vec3(1.0, .05, .07) * (glow(p - vec2(-1.0, .0), .17) * 1.6 + glow((p - vec2(-2.2, .0)) * vec2(.22, 1.6), .34) * .60);
        c += colour * (glow((p - vec2(-.55, .22)) * vec2(.7, 1.4), .2) + glow((p - vec2(.55, .22)) * vec2(.7, 1.4), .2)) * 1.2;
        c += colour * glow((p - vec2(0.0, .5)) * vec2(.45, 1.0), .5) * .28;
        c += vec3(1.0) * step(.93, fract(t * .8 + seed)) * glow(p - vec2(-.2, -.34), .16);
        c *= mix(1.0, .6, day);
    } else if (kind == 1) {
        float r = q.y * .5 + .5;                                  // 0 far end, 1 at the lamp
        float w = mix(1.0, .06, r), x = q.x / w;
        float air = .55 + .9 * texture(noise, scr * vec2(1.3, 2.0) + t * .006).r;
        c = colour * exp(-x * x * 3.2) * pow(r, 1.5) * air * .17 * (1.0 - day);
    } else if (kind == 2) {
        float n = texture(noise, q * .16 + vec2(seed, seed * 1.7 + t * .035)).r * .6 + texture(noise, q * .37 + vec2(seed * 2.0, t * .06)).g * .4;
        a = fall(.15, 1.0, length(q)) * smoothstep(.34, .78, n) * gain;
        vec3 l = textureLod(night, scr, 5.0).rgb;
        c = mix(l * .85 + vec3(.05, .035, .07), vec3(.62, .52, .50), day) * a;
    } else {
        c = colour * (glow(q, .22) + glow(q, .5) * .35) * gain;
    }
    frag = vec4(c, a) * k * fade;
}
