// What the brain and the web share. A node is one thing that Jarvis has really saved, and a link is one that the owner agreed to.
{
  const T = window.THREE, clamp = (x, a, b) => Math.max(a, Math.min(b, x)), smooth = (a, b, x) => { x = clamp((x - a) / (b - a), 0, 1); return x * x * (3 - 2 * x); };
  // The colours are meant as they are written, so nothing may convert them.
  const rgb = (hex) => { const n = parseInt(hex.slice(1), 16); return new T.Color().setRGB((n >> 16) / 255, (n >> 8 & 255) / 255, (n & 255) / 255); };
  /** A spring without a bounce. It keeps its speed when its goal changes. */
  class Spring {
    constructor(at, pull = 90) { this.at = this.to = at; this.v = 0; this.pull = pull; }
    step(dt) { const c = 2 * Math.sqrt(this.pull); for (let n = Math.ceil(dt / .008), h = dt / n; n-- > 0;) { this.v += ((this.to - this.at) * this.pull - this.v * c) * h; this.at += this.v * h; } return this.at; }
    jump(to) { this.at = this.to = to; this.v = 0; }
    get calm() { return Math.abs(this.to - this.at) + Math.abs(this.v) < .002; }
  }
  /** Turning with a finger, a little way on after it lets go, and to a node that was opened. */
  class Turning {
    constructor(yaw, pitch, most) { this.yaw = new Spring(yaw, 26); this.pitch = new Spring(pitch, 26); this.most = most; this.vx = this.vy = 0; this.held = this.aimed = false; }
    hold(yes) { this.held = yes; if (yes) { this.yaw.jump(this.yaw.at); this.pitch.jump(this.pitch.at); this.vx = this.vy = 0; this.aimed = false; } }
    drag(dx, dy) { this.yaw.jump(this.yaw.at + dx * .0085); this.pitch.jump(clamp(this.pitch.at + dy * .006, -this.most, this.most)); this.vx = dx * .0085; this.vy = dy * .006; }
    aim(yaw, pitch) { this.yaw.to = yaw + Math.round((this.yaw.at - yaw) / 6.28318) * 6.28318; this.pitch.to = pitch; this.vx = this.vy = 0; this.aimed = true; }
    step(dt, still) {
      if (!this.held && !this.aimed) { const k = still ? 0 : 1; this.vx *= k * Math.exp(-dt * 3); this.vy *= k * Math.exp(-dt * 5); this.yaw.jump(this.yaw.at + this.vx * dt * 50); this.pitch.jump(clamp(this.pitch.at + this.vy * dt * 50, -this.most, this.most)); }
      if (still) { this.yaw.jump(this.yaw.to); this.pitch.jump(this.pitch.to); }
      this.yaw.step(dt); this.pitch.step(dt);
    }
    get calm() { return this.yaw.calm && this.pitch.calm && Math.abs(this.vx) < .0005 && !this.held; }
  }
  const attribute = (g, name, list, size) => { const a = new T.Float32BufferAttribute(list, size); g.setAttribute(name, a); return a; };
  const each = (g, name, count, size) => { const a = new T.InstancedBufferAttribute(new Float32Array(Math.max(1, count) * size), size); g.setAttribute(name, a); return a; };
  /** Always the same number from 0 to 1 for the same input. */
  const hash = (x, y, z) => { const s = Math.sin(x * 127.1 + y * 311.7 + z * 74.7) * 43758.5453; return s - Math.floor(s); };
  window.MEMORY = { T, clamp, smooth, rgb, Spring, Turning, attribute, each, hash, ease: (dt, rate) => 1 - Math.exp(-dt * rate) };
}
