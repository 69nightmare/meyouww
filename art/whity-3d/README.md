# Whity in 3D

| File | What it is | Opens in |
|---|---|---|
| `whity.blend` | The full model: skin, live fur, skeleton, eyes, mouth, studio lights | Blender 5.3 or newer |
| `whity.glb` | A light version for phones and web, with baked coat and movements | Any glTF viewer, three.js, Android SceneView/Filament |
| `previews/` | Pictures and a turntable video | |

## In Blender

- **Take a picture:** press F12. Renders use every hair, so the first one takes a few minutes.
- **Change the fur:** select `Whity fur` and open the wrench tab. Amount, Length, Fluff, Hair thickness, Tufts, Tuft size and Waviness are sliders. `Shown while editing` only thins the fur in the 3D view.
- **Pose her:** select `Whity skeleton` and switch to Pose Mode. The eyelids, ears, jaw, eyes and tail have their own bones.
- **Ready-made poses and movements** (Action editor): `Picture pose`, `Standing`, `Sitting`, `Idle` (4 s loop), `Happy` (2 s loop), `Head tilt` (3.5 s).
- `Exact match to the picture` (Shape Keys on `Whity`) holds small corrections for `Picture pose` only. Set it to 0 for every other pose.

Units are real metres. Her size assumes her eyes are 6.2 cm apart; scale the skeleton object if a tape measure says otherwise.

## In the phone and web version

- Movements: `Idle`, `Happy`, `Head tilt`, `Standing`, `Sitting`.
- The skin mesh carries a custom attribute `_FURDIR` (three.js calls it `_furdir`): how far and which way the coat reaches at each point, in metres. A viewer can draw thin shells along it for soft fur. Viewers that ignore it still show the painted coat.

## Rights

Made for the app owner from their own pictures of Whity; the coat is painted from one of them. Not licensed for reuse by others, like the sticker packs (see `ASSETS.md`). The photos themselves are not stored here.
