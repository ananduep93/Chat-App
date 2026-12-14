// Ringtone and ringback made with Web Audio, so no sound files are needed.
let ctx = null;
let timer = null;
let nodes = [];

function audio() {
  if (!ctx) ctx = new (window.AudioContext || window.webkitAudioContext)();
  if (ctx.state === "suspended") ctx.resume().catch(() => {});
  return ctx;
}

function beep(freqs, ms, gain = 0.12) {
  const a = audio();
  const g = a.createGain();
  g.gain.value = 0;
  g.connect(a.destination);
  const t = a.currentTime;
  g.gain.linearRampToValueAtTime(gain, t + 0.02);
  g.gain.setValueAtTime(gain, t + ms / 1000 - 0.03);
  g.gain.linearRampToValueAtTime(0, t + ms / 1000);
  for (const f of freqs) {
    const o = a.createOscillator();
    o.type = "sine";
    o.frequency.value = f;
    o.connect(g);
    o.start(t);
    o.stop(t + ms / 1000 + 0.05);
    nodes.push(o);
  }
}

function loop(fn, every) {
  stop();
  fn();
  timer = setInterval(fn, every);
}

export function stop() {
  clearInterval(timer);
  timer = null;
  nodes.forEach((n) => { try { n.stop(); } catch {} });
  nodes = [];
}

export const tones = {
  /** Incoming call: two short rising chimes every 2.5 s. */
  ringtone: () => loop(() => {
    beep([659, 988], 220, 0.15);
    setTimeout(() => timer && beep([784, 1175], 260, 0.15), 300);
  }, 2500),
  /** Outgoing call: the usual ringback tone, 2 s on, 4 s off. */
  ringback: () => loop(() => beep([440, 480], 2000, 0.06), 6000),
  /** Short notification sound. */
  message: () => { beep([880], 90, 0.08); setTimeout(() => beep([1320], 120, 0.08), 110); },
  stop,
};
