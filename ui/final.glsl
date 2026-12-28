#version 300 es
// The camera: glow, a wide lens streak, film colours, darker corners and fine grain.
precision highp float;
uniform sampler2D X, G, W, L; uniform float T; uniform vec4 S; // S: streak, dim, unused, unused
in vec2 v; out vec4 o;
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
void main() {
  vec2 d = v - .5; vec2 ca = d * dot(d, d) * .010; vec3 c = vec3(texture(X, v + ca).r, texture(X, v).g, texture(X, v - ca).b);
  c += texture(G, v).rgb * .30 + texture(W, v).rgb * .34 + texture(L, v).rgb * S.x; c *= S.y;
  c = c * (2.51 * c + .03) / (c * (2.43 * c + .59) + .14); c = pow(clamp(c, 0., 1.), vec3(1. / 2.2));
  c = mix(c, c * c * (3. - 2. * c), .28); c *= 1. - .55 * smoothstep(.28, .85, length(d * vec2(.95, 1.)));
  o = vec4(c + (hash(gl_FragCoord.xy + fract(T) * 91.) - .5) * .022, 1);
}
