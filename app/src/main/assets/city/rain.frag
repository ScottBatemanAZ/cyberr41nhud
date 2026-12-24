#version 300 es
precision mediump float;
in vec2 q; in vec4 tint;
uniform float snow, fade;
out vec4 frag;
float fall(float a, float b, float x) { return 1.0 - smoothstep(a, b, x); }

void main() {
    float a;
    if (q.y > 1.5) {                                              // splash: a small crown
        vec2 d = vec2(q.x, q.y - 3.5);
        a = fall(.0, .34, abs(length(d * vec2(1.0, 1.25)) - .55)) * fall(-.3, .45, d.y);
    } else if (snow > .5) a = fall(.1, 1.0, length(q));
    else a = (1.0 - q.x * q.x) * smoothstep(-1.0, .9, q.y) * fall(.9, 1.0, q.y);
    frag = vec4(tint.rgb * tint.a * a * fade, 0.0);
}
