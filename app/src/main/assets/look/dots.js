// What every character made of dots shares: reading packed dots, their size on the screen, and gathering out of the air.
window.DOTS = {
  /** How many real pixels one pixel of the page has now. */
  ratio: { value: 1 },
  /** x y z (int16, fiftieths), normal (int8), tone (uint8). */
  read(T, packed) {
    const raw = Uint8Array.from(atob(packed), (c) => c.charCodeAt(0)), n = raw.length / 10, view = new DataView(raw.buffer), p = new Float32Array(n * 3), m = new Float32Array(n * 3), tone = new Float32Array(n), id = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) { for (let k = 0; k < 3; k++) { p[i * 3 + k] = view.getInt16(i * 10 + k * 2, true) / 50; m[i * 3 + k] = view.getInt8(i * 10 + 6 + k) / 127; id[i * 3 + k] = (i * [.754877, .569840, .324718][k] + .37 * k) % 1; } tone[i] = raw[i * 10 + 9] / 255; }
    const g = new T.BufferGeometry(); g.setAttribute('position', new T.BufferAttribute(p, 3)); g.setAttribute('nor', new T.BufferAttribute(m, 3)); g.setAttribute('tone', new T.BufferAttribute(tone, 1)); g.setAttribute('id', new T.BufferAttribute(id, 3)); return g;
  },
  uniforms: (T) => ({ t: { value: 0 }, level: { value: 0 }, w: { value: new T.Vector4() }, gather: { value: 0 }, poke: { value: new T.Vector3(9999, 0, 0) }, pixel: { value: .004 }, ratio: window.DOTS.ratio, tint: { value: new T.Color('#fff') }, amount: { value: 0 }, beam: { value: 9999 } }),
  // size: a dot's width in the character's own units. gathered: from a loose cloud to its place.
  HEAD: `uniform float t, level, gather, pixel, ratio, amount, beam; uniform vec4 w; uniform vec3 poke, tint;
    float dotSize(float wide, vec4 m) { return max(1.1, wide * length(modelViewMatrix[0].xyz) / (pixel * -m.z) * ratio); }
    vec3 gathered(vec3 p, vec3 id, float spread) { float k = clamp(gather * 1.5 - id.x * .5, 0., 1.); k = k * k * (3. - 2. * k); float a = id.y * 6.283 + (1. - k) * 2.2, r = spread * (.55 + id.z); vec3 far = vec3(cos(a) * r, (id.x - .5) * spread * 2.4, sin(a) * r); return mix(far, p, k); }`,
  /** Places and colours all over someone who faces us, to come apart into: x and y as shares of his reach, and r, g, b. */
  sample(T, group, size, parts, count) {
    const out = new Float32Array(count * 5), home = group.matrixWorld.clone(); group.updateMatrixWorld(true); home.copy(group.matrixWorld).invert(); const at = new T.Vector3(), way = new T.Vector3(), all = parts.reduce((n, p) => n + p.share, 0); let i = 0;
    for (const part of parts) {
      const m = home.clone().multiply(part.object.matrixWorld), turn = new T.Matrix3().getNormalMatrix(m), total = part.position.count, end = Math.min(count, i + Math.round(count * part.share / all));
      for (let tries = 0; i < end && tries < count * 6; tries++) { const k = Math.floor((tries * .754877 + .1) % 1 * total); way.fromBufferAttribute(part.normal, k).applyMatrix3(turn); if (way.z <= 0) continue; at.fromBufferAttribute(part.position, k).applyMatrix4(m); out[i * 5] = at.x / size; out[i * 5 + 1] = -at.y / size; const c = part.colour(k); out[i * 5 + 2] = c[0]; out[i * 5 + 3] = c[1]; out[i * 5 + 4] = c[2]; i++; }
    }
    return out.subarray(0, i * 5);
  },
  FRAG: 'uniform float gather; varying vec3 c; varying float a; void main() { float r = length(gl_PointCoord - .5); if (r > .5 || a < .015) discard; gl_FragColor = vec4(c, a * (1. - smoothstep(.36, .5, r)) * smoothstep(0., .3, gather)); }',
};
