# Aerial

A one-button flying game. The mechanics follow the classic open-source flap-game model, the art is layered pixel art, and the hero is a fluid, acrobatic spirit.

## Play on a laptop

Open `web/index.html` in any modern browser. Nothing needs to be installed or served.

| Key | Action |
| --- | --- |
| Space / Up / Enter / click / tap | Flap |
| 1–6 | Weather: calm, windy, rain, thunderstorm, snow, mist |
| T | Jump the clock forward ⅛ of a day |
| M | Mute |
| H | Hide the key hints |

## What's inside

- **Mechanics** (`web/src/game.js`): a fixed 30 Hz simulation that uses the FlapPyBird constants (gravity 1 px/tick, flap −9, terminal velocity 10, pipe speed 4 px/tick, gap 100 px in a 512 px world). Rendering interpolates between ticks so it stays smooth at any frame rate.
- **Environment** (`web/src/env.js`): a 3.5-minute day/night cycle, an automatic weather cycle, five parallax layers, clouds, stars and the Milky Way, aurora, shooting stars, rainbows after rain, lightning, fireflies, god rays, snow that builds up, and glowing crystals.
- **Hero** (`web/src/hero.js`): a procedural skeleton with 19 random rising moves (flips, twists, corkscrews, wing strokes, splits and more) and 11 falling styles, plus a verlet scarf, afterimages and a light trail. All of it is cosmetic, so the hitbox is always a fixed circle.
- **Sound** (`web/src/audio.js`): synthesized live with the Web Audio API. It includes generative music that follows the time of day, wind, rain, thunder, birds, crickets, owls and wind chimes, and a distinct whoosh for each move.
