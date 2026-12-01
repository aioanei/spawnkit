# 2D presentation facilities — C1 (R3 subset)

Tracked by [issue #44](https://github.com/aioanei/spawnkit/issues/44). This is item C1 of the
[contest delivery track](plans/2026-11-20-engine-foundation-revision.md#contest-delivery-track).

## Components (`core/graphics`)

`Graphics2D(builder)` installs presentation components through the public SDK, the same way any extension does.
Each comes with a descriptor, so the generated inspector, rules and agents can edit it without custom code.

| Component | Properties | Notes |
|---|---|---|
| `Transform2D` | x, y, rotation (degrees, clockwise), scaleX/scaleY (advanced) | Local to the parent; composed through the R2b hierarchy. y points down. |
| `Shape2D` | form (rectangle or ellipse), width, height, color, layer, visible | Centred on the object's origin. |
| `Sprite2D` | asset, width, height, tint (advanced), layer, visible | References a project asset ID. A missing image draws a visible placeholder. |
| `Text2D` | text, size, color, layer, visible | One line centred on the object; `size` is the line height in world units. Hit tests use an estimated box (0.6 × size per letter). Added in C4a. |
| `Camera2D` | zoom, active | The first active camera in scene order is used. |

`ValueKind.Color` (ARGB in a `Long`) was added to descriptors for color pickers. Colors are not bound to programs
yet.

## Render list

`graphics.renderList(world)` reads a world and returns:

- **Draw order:** items sorted by ascending layer, then scene order (parents before children, siblings in order,
  roots by slot). A stable sort keeps scene order within a layer.
- **Placement:** each item's local-to-world `Affine2D`, plus the resolved world transform of every object.
- **Camera:** the active `CameraView`.
- **`hitTest(x, y)`:** the topmost visible item at a world point, honouring rotation, scale and ellipses. The editor
  uses it for selection.

`ViewTransform` maps world coordinates to a pixel viewport (`worldToScreen`, `toWorld`) from a camera, the viewport
size and pixels per unit.

Presentation uses trigonometry and floating-point transforms. It only reads the world and never changes simulation
state, so the deterministic simulation contract is unaffected.

## Renderer (`render`)

`RuntimeCanvas(frame, …)` and `DrawScope.drawRenderList(…)` draw a render list with Compose: shapes, sprites from
supplied `ImageBitmap`s (with tint), an optional grid and selection outlines. The editor viewport and exported
players share this renderer, so what creators see while editing is what players see. It compiles for Android,
desktop, iOS, JS and Wasm.

![Runtime canvas](media/runtime-canvas.png)

The image above is produced by `RuntimeCanvasRenderTest` (JVM), which renders a runtime scene offscreen with Skia and
asserts actual pixel colors: the ground, the hero drawn over the ground where both overlap (layer order), and the
camera-relative sun position. A second test draws text: it is centred on its object, a higher-layer shape covers
it, and nothing is drawn far from the object. The renderer lays text out once at a reference size with Compose's
`TextMeasurer` and scales one line to the item's world height, so text zooms with the scene. `drawRenderList` draws
text only when given a `TextMeasurer`; `RuntimeCanvas` always supplies one.

![Text rendering](media/runtime-canvas-text.png)

Invalid camera zoom values set natively are ignored or clamped, and the grid spacing
adapts in powers of ten with a bounded line count.

## Sprite sheets, mirroring and tiles (C20)

`Sprite2D` gained six properties, each written by its codec only when it differs from its default, so earlier saves
and state hashes are unchanged:

| Property | Default | Meaning |
|---|---|---|
| `columns`, `rows` | 1, 1 | the image is a grid of equal cells; one cell is drawn |
| `frame` | 0 | the cell in the row, counting from the left; wraps past the last column |
| `row` | 0 | the row of cells; wraps past the last row |
| `flipX` ("Mirror") | false | draws the cell mirrored left to right |
| `repeat` ("Repeat as tiles") | false | fills the width and height with tiles |

Tiles are drawn at the cell's pixel size divided by 16 world units (16 px = 1 unit), so a 16 px tile covers 1 unit.
The last tile is clipped, and at most 256 tiles are drawn per axis. Rules read and write `sprite_frame`
and the other sheet fields like any property. `PixelPng` (`core/editing`) writes the PNG for generated kit art. See
[Pixel kit (C20)](gameplay.md#pixel-kit-c20).

## Camera views and parallax (C21)

Set a camera's **View** to **As drawn**, **Top-down: lower objects in front**, or **Isometric 2.5D**.
The top-down and isometric views sort objects within each layer. In the inspector, negative layers are
**Background**, layer 0 is **Play**, and positive layers are **Front**.

An object's **Distance** sets its parallax. At 1, the scenery moves normally as the camera pans. At 0, it
stays fixed against the viewport as the camera pans. Children inherit their parent's distance and can use
a smaller multiplier. The Sky kit piece uses 0.3 for its clouds and 0.6 for its hills. Parallax changes only where
an object is drawn: gameplay taps and touching use its world position, so an object with a Distance below 1 is
tapped where it would be without parallax.

The isometric view projects shapes and repeating tiles onto a diamond grid. Other sprites and text stand
upright with their feet on the projected ground. During Play, tap an upright object near its feet to match
its world-space hit box. Objects inside the active camera, such as the Score label, are its heads-up display: in
isometric view they keep their offset from the camera and stand upright at their own size instead of being projected,
and `RenderList.toWorld` maps a tap on them to the point of the object it lands on, so camera-held buttons work in
every view. The editing viewport stays flat for object placement. Rules and physics use the
same coordinates in every view. [Movement, physics and views](gameplay.md#movement-physics-and-views-c21).

## Evidence

- `Graphics2DTest` (common, all core targets) covers:
  - transform composition through the hierarchy, and inverses;
  - layer and scene draw order, including hidden items;
  - hit tests on rotated, scaled and elliptical items and across layers;
  - camera and viewport conversion;
  - descriptor edits, including invalid color and choice;
  - checkpoint round trip;
  - text draw order, estimated bounds, editing and checkpoints.
- `RuntimeCanvasRenderTest` (JVM) checks pixels as described above.

## Not yet

- Tilemaps.
- Multi-line text, fonts and game UI layout.
