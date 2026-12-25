#version 300 es
// One quad in design pixels: centre, half size, turn; flip mirrors it into the wet deck.
precision highp float;
uniform vec4 box; uniform float turn, flip;
out vec2 q, scr;
void main() {
    q = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0 - 1.0;
    vec2 o = q * box.zw; float s = sin(turn), c = cos(turn);
    vec2 p = box.xy + vec2(o.x * c - o.y * s, o.x * s + o.y * c);
    if (flip > .5) p.y = 1360.0 - p.y;
    scr = p / vec2(1920.0, 1080.0);
    gl_Position = vec4(p / vec2(960.0, -540.0) + vec2(-1.0, 1.0), 0.0, 1.0);
}
