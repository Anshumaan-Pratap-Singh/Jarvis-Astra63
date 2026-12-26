#use dots
#use dyed
attribute vec3 position;
varying vec3 c; varying float a; void main() { vec4 m = modelViewMatrix * vec4(position, 1.), o = modelViewMatrix[3];
  a = (.42 + .58 * max(w.y, w.z)) * smoothstep(-.9, .7, (m.z - o.z) / length(modelViewMatrix[0].xyz)) * smoothstep(.7, 1., gather) * there(dye);
  c = mix(dyed(vec3(.86, .92, 1.), dye, 1.), tint, amount * .7); gl_PointSize = max(1.6, .030 * length(modelViewMatrix[0].xyz) / (pixel * -m.z) * ratio);
  gl_Position = projectionMatrix * m; }
// ---- fragment ----
#use dots-fragment
