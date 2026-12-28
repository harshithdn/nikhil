#version 300 es
// Nikhil's 3D stage: a character inside a glowing metal portal, voice-driven light bars, stage lights, solid letters and a mirror floor.
// The phone and the PC both draw this file.
precision highp float;
uniform vec2 R;     // size in pixels
uniform float T;    // seconds
uniform vec2 P;     // slow clocks that speed up with energy
uniform vec4 E;     // energy, voice, power, intro, each 0..1
uniform vec4 C;     // camera: turn, lift, scroll, height of the portal on the screen
uniform vec3 A, B;  // the two colours of the mood
uniform sampler2D N, M, W; // character, its depth and light maps, the letters
out vec4 o;
const float FLOOR = -1.20, PI = 3.14159;

float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, -s, s, c); }
float panel(vec3 d, vec3 k, vec2 size, float soft) { float f = dot(d, k); vec3 u = normalize(cross(k, vec3(0, 1, 0))), v = cross(u, k); vec2 q = abs(vec2(dot(d, u), dot(d, v)) / max(f, .001)), e = smoothstep(size + soft, size - soft, q); return e.x * e.y * step(0., f); }
vec3 studio(vec3 d) { // soft lamps around the stage, seen in the metal
  vec3 c = mix(vec3(.01, .01, .025), vec3(.05, .04, .11), smoothstep(-.6, 1., d.y));
  c += vec3(1., .97, 1.05) * 2.6 * panel(d, normalize(vec3(-.5, .75, .55)), vec2(.5, .25), .12) + mix(B, vec3(1), .3) * 2.4 * panel(d, normalize(vec3(.95, .1, .35)), vec2(.18, .9), .12) + mix(A, vec3(1), .3) * 2.0 * panel(d, normalize(vec3(-.95, -.05, .35)), vec2(.18, .9), .12);
  return c + mix(A, B, .5) * .5 * smoothstep(-.3, -1., d.y);
}
vec3 tint(float a) { return mix(A, B, .5 + .5 * sin(a)); }
float bell(float x, float w) { x /= w; return exp(-x * x); }

// the portal: a bevelled metal ring with a strip of light in it
float metal(vec3 p) { vec2 q = vec2(length(p.xy) - 1., p.z), b = abs(q) - vec2(.040, .048); float d = length(max(b, 0.)) + min(max(b.x, b.y), 0.) - .014; vec2 g = abs(q - vec2(-.010, .062)) - vec2(.011, .012); return max(d, -(max(g.x, g.y))); }

// the energy field behind the character, in layers for depth
vec3 well(vec3 ro, vec3 rd, float r0) {
  vec3 c = vec3(0);
  for (int i = 0; i < 4; i++) {
    float k = float(i), z = -.12 - .42 * k; vec3 p = ro + rd * ((z - ro.z) / rd.z); float r = length(p.xy), w = P.x * (1. - .12 * k); vec2 q = p.xy * (1.5 + .25 * k); q *= rot(r * 1.7 - w * .9 + k * 1.9);
    q += sin(q.yx * 1.9 + w * 1.3 + k) * .60; q += sin(q.yx * 3.3 - w * 1.7) * .32; q += sin(q.yx * 6.7 + w * 2.3) * .13; float g = sin(q.x * 1.7) * cos(q.y * 1.5) + .18 * sin(q.x * 4.), s = .016 / (g * g + .016), v = .5 + .5 * sin(q.x + q.y);
    c += mix(B, A, smoothstep(.2, .8, v)) * (s * (.26 + .34 * E.x + .40 * E.y) + v * .05) * exp(-k * .50);
  }
  float a = atan((ro + rd * (-ro.z / rd.z)).y, (ro + rd * (-ro.z / rd.z)).x), rays = .5 + .5 * sin(a * 9. + P.x * 1.4 + sin(a * 5. - P.x * 2.) * 1.6); rays *= .5 + .5 * sin(a * 23. - P.x * 1.1);
  c += mix(A, vec3(1), .15) * (.16 * bell(r0, .8) + rays * .26 * smoothstep(.15, .9, r0) * (.4 + E.x)) * (.5 + .7 * E.y + .4 * E.x); c *= smoothstep(1.35, .45, r0); return c * (.06 + .94 * E.z);
}

float ring(vec3 ro, vec3 rd, vec3 n, float rad, float wide, float px, out float t, out float a) {
  float dn = dot(rd, n); t = -dot(ro, n) / dn; a = 0.; if (t < 0.) return 0.; vec3 p = ro + rd * t, u = normalize(cross(n, vec3(.31, .9, .2))), v = cross(n, u); a = atan(dot(p, v), dot(p, u));
  float aa = px * t / max(abs(dn), .12), d = abs(length(p) - rad); return smoothstep(wide + aa, max(wide - aa, 0.), d) * wide / (wide + aa * .5) + .05 * exp(-d * 26.);
}
float dust(vec2 q, float z, float seed) {
  q = q * z + vec2(C.x, -C.y) * .30 * z + vec2(T * .012, -T * .03) * (1. + seed * .3); vec2 i = floor(q), f = fract(q) - .5; float h = hash(i + seed); vec2 off = (vec2(hash(i + 3.1 + seed), hash(i + 7.7 + seed)) - .5) * .55; float r = mix(.012, .080, hash(i + 1.7) * hash(i + 9.2)), d = length(f - off);
  return smoothstep(r, r * .55, d) * (.55 + .45 * smoothstep(r * .5, r * .95, d)) * step(.60, h) * max(.45 + .55 * sin(T * (.3 + h) + h * 60.), 0.) * .030 / (r + .012);
}
float beam(vec2 p, vec2 from, float dir, float wide) { p -= from; p *= rot(dir); float l = -p.y; return l > 0. ? exp(-pow(p.x / (wide * (l + .06)), 2.)) * exp(-l * 1.35) : 0.; }
vec2 onCard(vec3 p) { return vec2((p.x / .00164 + 596.) / 1141., 1. - ((.13 - p.y) / .00164 + 800.) / 1600.); } // place on the character picture

void main() {
  vec2 q = (gl_FragCoord.xy * 2. - R) / R.y, uv = q; uv.y -= C.w + C.z * .55; float px = 2. / R.y / 1.55, j = .25 + .5 * fract(52.9829 * fract(dot(gl_FragCoord.xy + floor(T * 60.) * 5.588, vec2(.06711, .00584))));
  float in3 = 1. - pow(1. - E.w, 3.), dist = mix(2.2, 5.0, in3) + C.z * 1.6, yaw = C.x * .34 + sin(T * .37) * .055 + (1. - in3) * .9, lift = .045 + C.y * .20 + sin(T * .29) * .018;
  vec3 ro = vec3(sin(yaw) * cos(lift), sin(lift), cos(yaw) * cos(lift)) * dist, f = normalize(-ro), s = normalize(cross(f, vec3(0, 1, 0))), u = cross(s, f), rd = normalize(f * 1.55 + s * uv.x + u * uv.y);
  float live = .10 + .90 * E.z, open = smoothstep(.15, .8, E.w);

  // haze, stage lights and far lights out of focus
  vec3 c = vec3(.004, .004, .012) + (B * .13 * exp(-3. * length(uv - vec2(-.44, .30))) + A * .13 * exp(-3. * length(uv - vec2(.46, .02)))) * live; float sway = sin(T * .45) * .16, sway2 = sin(T * .37 + 2.) * .16;
  c += (mix(A, vec3(1), .25) * beam(uv, vec2(-.40, .78), -.50 + sway, .17) + mix(B, vec3(1), .25) * beam(uv, vec2(.40, .78), .50 + sway2, .17) + mix(A, B, .5) * .7 * (beam(uv, vec2(-.13, .80), -.12 - sway2, .10) + beam(uv, vec2(.13, .80), .12 - sway, .10))) * (.22 + .22 * E.x + .30 * E.y) * E.z * open;
  for (int i = 0; i < 9; i++) { float k = float(i); vec2 at = vec2(sin(k * 2.4 + 1.) * .54, -.10 + .84 * fract(k * .618 + .2)) + vec2(-C.x, C.y) * (.06 + .02 * k) + .018 * vec2(sin(T * .2 + k), cos(T * .17 + k * 2.)); float r = .030 + .050 * fract(k * .37), d = length(uv - at); c += mix(A, B, fract(k * .53)) * smoothstep(r, r * .88, d) * (.45 + .55 * smoothstep(r * .4, r, d)) * .085 * (.6 + .4 * sin(T * .5 + k * 1.7)) * live; }

  // mirror floor with lines running towards you
  if (rd.y < 0.) {
    float tf = (FLOOR - ro.y) / rd.y; vec3 p = ro + rd * tf; float r = length(p.xz), fade = exp(-max(tf - 4., 0.) * .22) * smoothstep(9., 2., r), rip = sin(r * 13. - T * 5.) * exp(-r * .8) * (.10 * E.x + .9 * E.y); vec3 n = normalize(vec3(p.x / max(r, .01) * rip * .07, 1, p.z / max(r, .01) * rip * .07)), m = reflect(rd, n);
    vec2 g = abs(fract(vec2(p.x, p.z - T * .10 * (.3 + E.x)) * 1.6) - .5), gw = vec2(px * tf * 1.6, px * tf * 1.6 / max(-rd.y, .05)); float grid = max(smoothstep(gw.x * 1.4 + .008, 0., .5 - g.x), smoothstep(gw.y * 1.4 + .008, 0., .5 - g.y));
    vec3 pool = (A * smoothstep(1.2, -1.2, p.x) + B * smoothstep(-1.2, 1.2, p.x)); c += fade * pool * (.20 * exp(-r * .95) * (.5 + E.x + 1.4 * E.y) + grid * .16 * exp(-r * .55) * (.6 + .6 * E.x) + .10 * max(rip, 0.) * exp(-r * .6)) * live;
    if (p.z > 0. && m.z < 0.) { vec3 h = p + m * (-p.z / m.z); float hr = length(h.xy), high = max(h.y - FLOOR, 0.), w = .025 + .16 * high, melt = exp(-high * 1.75), at = atan(h.y, h.x); c += fade * live * melt * (tint(at + P.y * .4) * (.85 * bell(hr - 1., w) * (.75 + .4 * E.x + .7 * E.y)) + mix(A, B, .5 + .4 * h.x) * .12 * smoothstep(1.05, .75, hr) * (.6 + E.x + E.y)); }
  }

  // solid letters behind the portal
  float zt = -.30; vec3 lt = vec3(0); float cover = 0.;
  for (int i = 0; i < 9; i++) { float z = zt - float(i) * .016; vec3 p = ro + rd * ((z - ro.z) / rd.z); vec2 k = vec2(p.x / 2.30 + .5, (p.y - 1.40) / .46); if (k.x < 0. || k.x > 1. || k.y < 0. || k.y > 1.) continue; float al = texture(W, k).a * smoothstep(0., 1., clamp(open * 2.2 - abs(k.x - .5) * 1.6, 0., 1.)); if (al * (1. - cover) < .02) continue;
    float sweep = bell(p.x + p.y * .35 - 2.6 * fract(T * .11) * 1.6 + 2.0, .16); vec3 face = mix(mix(B, vec3(1), .45), mix(A, vec3(1), .70), smoothstep(.15, .85, k.y)) * (.52 + .20 * k.y) + vec3(1.) * sweep * 1.3; lt += (1. - cover) * al * (i == 0 ? face * (.25 + .75 * E.z) : mix(A, B, .5 + .5 * p.x) * (.30 - .026 * float(i)) * live); cover += (1. - cover) * al; }
  c = mix(c, lt, cover) ;

  // inside the portal
  float body = 0., tp = -ro.z / rd.z; vec3 h = ro + rd * tp; float hr = length(h.xy), ha = atan(h.y, h.x), seen = 1e3; float inner = smoothstep(.972, .960, hr) * step(0., tp);
  if (inner > 0.) c = mix(c, vec3(.008, .006, .022) + well(ro, rd, hr) * open + mix(A, B, .5 + .5 * h.x) * .30 * smoothstep(.66, 1., hr) * live * smoothstep(.7, 1., open), inner);

  // light bars that follow the voice
  if (hr > 1.06 && hr < 1.62) { float n = 92., id = floor((abs(atan(h.x, h.y)) / PI) * n * .5), fr = fract((abs(atan(h.x, h.y)) / PI) * n * .5) - .5, beat = .5 + .5 * sin(T * (5. + 4. * hash(vec2(id, 3.))) + id * 2.4), hill = .35 + .65 * pow(.5 + .5 * cos(id * .41 + T * .7), 2.), len = .018 + (.05 * E.x + .40 * E.y) * hill * beat + .012 * beat * E.z, d = hr - 1.095;
    float bar = smoothstep(.36, .26, abs(fr)) * smoothstep(-.004, .004, d) * smoothstep(len + .006, len - .006, d); c += (mix(tint(ha + P.y * .4), vec3(1), .12) * bar * (.62 + .9 * smoothstep(0., .3, d)) + tint(ha) * .10 * exp(-abs(d) * 9.) * (.3 + E.y)) * live * open; }

  // the metal ring itself
  if (abs(hr - 1.) < .20 && tp > 0.) { float t = tp - .17 / abs(rd.z), d = 1.; for (int i = 0; i < 16; i++) { d = metal(ro + rd * t); t += d * .9; if (d < .0012) break; }
    if (d < .008) { vec3 p = ro + rd * t; vec2 e = vec2(.002, 0); vec3 n = normalize(vec3(metal(p + e.xyy) - metal(p - e.xyy), metal(p + e.yxy) - metal(p - e.yxy), metal(p + e.yyx) - metal(p - e.yyx))); float a = atan(p.y, p.x), v = length(p.xy) - 1., nv = max(dot(n, -rd), 0.);
      vec3 m = studio(reflect(rd, n)) * mix(vec3(.42, .43, .52), vec3(1), pow(1. - nv, 5.)) + vec3(.012, .012, .020); float notch = smoothstep(.10, .06, abs(fract(a * 60. / (2. * PI)) - .5)) * step(.012, v) * step(.04, p.z); m *= 1. - .8 * notch;
      float groove = bell(v + .010, .013) * step(.036, p.z), run = pow(.5 + .5 * cos(a - P.y * 1.3), 18.) + pow(.5 + .5 * cos(a - P.y * 1.3 + PI), 18.); m += (tint(a + P.y * .4) * 1.25 + vec3(1.) * run * 1.7) * groove * live * smoothstep(0., .1, open * 1.05 - abs(a + PI * .5) / (2. * PI) * .0 - (1. - open) * hash(vec2(floor(a * 6.), 1.)));
      m += tint(a + P.y * .4) * .22 * smoothstep(.05, -.05, v) * live; c = mix(c, m, smoothstep(.008, .002, d)); seen = t; } }

  // the character: a painted relief with real depth, lit by the stage
  { float z0 = .06, deep = .34, t0 = (z0 + deep - ro.z) / rd.z, t1 = (z0 - ro.z) / rd.z, st = (t1 - t0) / 12., t = t0 + st * j; vec2 k = vec2(0); float hz = 0.; bool hit = false; float rise = (1. - smoothstep(.25, .95, E.w)) * .9, breathe = sin(T * 1.25) * .006 * E.z;
    for (int i = 0; i < 13; i++) { vec3 p = ro + rd * t; p.y += rise; p.y -= breathe * (p.y + 1.); k = onCard(p); hz = texture(M, k).r * deep + z0; if (p.z <= hz) { hit = true; break; } t += st; }
    if (hit) { float lo = t - st, hi = t; for (int i = 0; i < 4; i++) { float mid = (lo + hi) * .5; vec3 p = ro + rd * mid; p.y += rise; p.y -= breathe * (p.y + 1.); if (p.z <= texture(M, onCard(p)).r * deep + z0) hi = mid; else lo = mid; } t = hi; }
    vec3 p = ro + rd * t; float y = p.y, rr = length(p.xy); p.y += rise; p.y -= breathe * (p.y + 1.); k = onCard(p); vec4 x = k.x > 0. && k.x < 1. && k.y > 0. && k.y < 1. ? texture(N, k) : vec4(0); float clip = mix(smoothstep(.958, .945, rr), 1., smoothstep(.05, .40, y)); x *= clip;
    if (x.a > .004) { vec2 e = vec2(1.5 / 360., 1.5 / 505.); vec3 mp = texture(M, k).rgb; vec3 n = normalize(vec3((texture(M, k - vec2(e.x, 0)).r - texture(M, k + vec2(e.x, 0)).r) * 5., (texture(M, k - vec2(0, e.y)).r - texture(M, k + vec2(0, e.y)).r) * 5., 1.)); vec3 b = pow(x.rgb / x.a, vec3(2.));
      float sw = T * .5, l1 = max(dot(n, normalize(vec3(-.85, .25 + .2 * sin(sw), .38))), 0.), l2 = max(dot(n, normalize(vec3(.88, .10 + .2 * cos(sw), .34))), 0.); float g = dot(b, vec3(.3, .55, .15)); b = mix(vec3(g) * vec3(.30, .32, .42), b, .12 + .88 * E.z);
      vec3 lit = b * (.50 + .20 * smoothstep(-.9, .5, y)) + b * (A * l1 + B * l2) * (.45 + .45 * E.x + .6 * E.y) * E.z; float side = smoothstep(-.35, .45, p.x); lit += mix(A, B, side) * mp.g * (.26 + .30 * E.x + .45 * E.y) * E.z * (.6 + .4 * n.y); lit += (mix(A, vec3(1), .45)) * mp.b * (.65 + .6 * E.x + 2.2 * E.y) * E.z;
      c = mix(c, lit, x.a); body = x.a; } }

  // rings of light flying around the character
  for (int i = 0; i < 2; i++) { float k = float(i), t, a; vec3 n = vec3(0, 1, 0); n.xy *= rot(.40 - .85 * k + .08 * sin(T * .3 + k)); n.yz *= rot(.30 + .16 * k + .06 * sin(T * .23 + k * 2.)); float b = ring(ro, rd, n, 1.22 + .10 * k, .0055, px, t, a); if (b <= 0.) continue;
    float sweep = pow(.5 + .5 * cos(a - P.y * (k == 1. ? -1.1 : 1.) - k * 2.), 12.), vis = (t > seen ? .0 : 1.) * (1. - body); c += (tint(a + k * 2.) * b * (.05 + 3.4 * sweep * (.35 + E.x)) + b * sweep * sweep * 1.8) * vis * E.z * open; }

  // your voice as a line of light on the floor's edge
  { float x = uv.x, env = exp(-x * x * 11.), y0 = -.395; for (int i = 0; i < 3; i++) { float k = float(i), am = (.0035 + .075 * E.y) * env * (1. - .25 * k), w = y0 + am * sin(x * (13. + 5. * k) + T * (6. + 2.2 * k) * (k == 1. ? -1. : 1.)) * cos(x * 4. - T * 1.3 * k); c += mix(mix(A, B, k * .5), vec3(1), .25) * .0011 / (abs(uv.y - w) + .0014) * env * (.10 + .9 * E.y + .10 * E.x) * E.z * open; } }

  c += mix(A, vec3(1), .35) * (dust(uv, 3.0, 1.) * 1.5 + dust(uv, 5.2, 4.) + dust(uv, 9., 8.) * .7) * live * (1. - .85 * body);
  c += mix(A, vec3(1), .5) * 1.6 * bell(E.w - .42, .10) * exp(-length(uv) * 3.); // flash when the portal opens
  o = vec4(max(c, 0.) * smoothstep(0., .22, E.w), 1);
}
