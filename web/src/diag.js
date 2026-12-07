'use strict';
// Lightweight runtime diagnostics: every 3 s logs frame pacing, audio state and signal level,
// render quality and any errors to the console (the Android app forwards these to logcat).
(function () {
  const errs = [];
  window.addEventListener('error', (e) => { errs.push(String(e.message) + ' @' + (e.filename || '').split('/').pop() + ':' + e.lineno); console.log('[diag-error] ' + errs[errs.length - 1]); });
  window.addEventListener('unhandledrejection', (e) => { errs.push('rejection: ' + (e.reason && e.reason.message || e.reason)); console.log('[diag-error] ' + errs[errs.length - 1]); });
  let n = 0, worst = 0, prev = 0, slow = 0, t0 = performance.now(), buf = null;
  function tick(now) {
    if (prev) { const d = now - prev; n++; if (d > worst) worst = d; if (d > 25) slow++; }
    prev = now;
    if (now - t0 > 3000) {
      const C = sfx.C;
      let rms = -1;
      if (C && sfx.analyser) {
        if (!buf) buf = new Float32Array(sfx.analyser.fftSize);
        sfx.analyser.getFloatTimeDomainData(buf);
        let s = 0; for (let i = 0; i < buf.length; i++) s += buf[i] * buf[i];
        rms = Math.sqrt(s / buf.length);
      }
      console.log('[diag] ' + JSON.stringify({
        rafPerSec: +(n * 1000 / (now - t0)).toFixed(1), worstMs: +worst.toFixed(1), slowFrames: slow,
        refreshMs: typeof refreshMs !== 'undefined' ? +refreshMs.toFixed(2) : null, frameDiv: typeof frameDiv !== 'undefined' ? frameDiv : null,
        q: typeof qLevel !== 'undefined' ? qLevel : null, canvas: cv.width + 'x' + cv.height, dpr: window.devicePixelRatio,
        audio: C ? C.state : 'none', audioTime: C ? +C.currentTime.toFixed(2) : 0, sampleRate: C ? C.sampleRate : 0,
        baseLatency: C && C.baseLatency, rms: +rms.toFixed(4), mobileMix: !!sfx.mobile, unlocked: !!sfx.unlocked, ch: sfx.ch,
        mode: S.mode, score: S.score, errors: errs.length,
      }));
      n = 0; worst = 0; slow = 0; t0 = now;
    }
    requestAnimationFrame(tick);
  }
  requestAnimationFrame(tick);
  console.log('[diag] start ' + navigator.userAgent);
})();
