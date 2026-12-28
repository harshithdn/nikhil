#version 300 es
// Soft glow: shrinks and blurs the bright parts. D is the step, K the brightness that starts to glow.
precision highp float;
uniform sampler2D X; uniform vec2 D; uniform float K; in vec2 v; out vec4 o;
void main() {
  vec3 c = texture(X, v).rgb * .227; const float w[4] = float[4](.194, .122, .054, .016);
  for (int i = 0; i < 4; i++) { vec2 d = D * (float(i) + 1.); c += (texture(X, v + d).rgb + texture(X, v - d).rgb) * w[i]; }
  o = vec4(K > 0. ? c * smoothstep(K * .4, K * 1.6, max(c.r, max(c.g, c.b))) : c, 1);
}
