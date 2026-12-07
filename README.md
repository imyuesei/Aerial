# Aerial

A one-button flying game. The mechanics follow the classic open-source flap-game model, the art is layered pixel art, and the hero is a fluid, acrobatic spirit.

## Android app

The APK is a native Android app written in Java; it does not use a web view. Each push builds a signed APK and publishes it under Releases.

- **Rendering:** the pixel-art world is drawn in software into small buffers, at about 144×256 on a phone, exactly pixel for pixel. A dedicated render thread, paced by the display's vsync through Choreographer, scales those buffers up onto a hardware-accelerated surface. The GPU blends the lights additively. The game runs at the screen's own refresh rate (60, 90 or 120 Hz).
- **Input:** touches are delivered unbuffered and applied at the start of the next frame. A tap runs the physics tick immediately; that time is borrowed from the 30 Hz accumulator, so the mechanics stay exact.
- **Sound:** a small synthesizer (`core/Synth.java`) provides oscillators, noise, filters, sample-accurate envelopes, reverb, compressor and limiter. It streams to a low-latency float `AudioTrack` from a high-priority audio thread. The mix is tuned for phone speakers.
- **Code:** `android/app/src/main/java/com/aerial/game/core/` is the platform-independent game (`Game`, `Env`, `Hero`, `Sound`, `Synth`, `Pix`, `Font`). `MainActivity`, `GameView`, `AndroidDisplay` and `AudioOut` are the Android host.

## Play on a laptop

The browser edition in `web/` is the same game. Open `web/index.html` in any modern browser. Nothing needs to be installed or served. On wide screens the game plays in a 9:16 portrait area, like the phone original.

| Key | Action |
| --- | --- |
| Space / Up / Enter / click / tap | Flap |
| Tap the score (or P / Esc) | Pause / resume |
| SOUND button (start screen) | Toggle music, score sounds, ambient + jumps |
| 1–6 | Weather: calm, windy, rain, thunderstorm, snow, mist |
| T | Jump the clock forward ⅛ of a day |
| M | Mute |
| H | Hide the key hints |

## What's inside

- **Mechanics** (`web/src/game.js`): a fixed 30 Hz simulation that uses the FlapPyBird constants (gravity 1 px/tick, flap −9, terminal velocity 10, pipe speed 4 px/tick, gap 100 px in a 512 px world). Rendering interpolates between ticks so it stays smooth at any frame rate.
- **Environment** (`web/src/env.js`): a 3.5-minute day/night cycle, an automatic weather cycle, five parallax layers, clouds, stars and the Milky Way, aurora, shooting stars, rainbows after rain, lightning, fireflies, god rays, snow that builds up, and glowing crystals.
- **Hero** (`web/src/hero.js`): a chibi pixel-art spirit, rasterized each frame onto the same pixel grid as the world, with an outline and top-light shading.
  - **Rising moves:** each flap builds a new move. It is either one of 23 hand-authored moves, varied on the fly, or a fully generated one: launch, middle and finish poses from a library of about 40, random spin (including half and triple flips), twists, timing and mirroring, plus layered effects such as wing beats, windmills, scissor kicks, bicycle legs and body waves.
  - **Falls:** each fall blends two random poses with one of six rotation styles (follow velocity, spin, sway, fixed, accelerate, wobble) and its own effects, and changes style partway through long falls. Idle, death and landing poses are randomized too.
  - **Balance zone:** an outer circle 6 units larger than the hitbox. Brushing a pillar or the ground plays one of 10 stumble types (knock, spin-out, trip, flail, wobble, flinch, twist-out, dazed, scramble, roll), each with random strength, direction and speed, plus stone chips, dizzy stars, a "!", an impact flash and an impact sound (thud, crack, "oof"). A stumble always plays in full: flapping during it only makes the hero scramble. The flight path is never affected.
  - Every change of action is cross-faded, and all of it is cosmetic: the hitbox is always a fixed circle.
- **Sound** (`web/src/audio.js`, and `Sound.java` in the app): synthesized live, using the Web Audio API in the browser and the built-in synthesizer in the app. It includes generative music that follows the time of day, wind, rain, thunder, birds, crickets, owls and wind chimes, and a distinct whoosh for each move.
