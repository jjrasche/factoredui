# factored-ui for agents

## Driving a window: the control port

Build or verify a screen (a world, a table, anything) by driving the window a person uses through its control port, and read it as text. The control port has two halves: eyes (`/tree`, `/get`) to read what is drawn and the live state, and hands (`/click`, `/set`, `/wheel`) to act. Pictures (`/shot`) are a receipt, never the check.

Launch:

- Build once: `./gradlew :kotlin-compose:installSpecWindow`.
- The window needs Java 21: the schema library on its class path (`kotlin-compose-schema`) is built as class file version 65. The first `java` on a PATH may be older and fail with `UnsupportedClassVersionError`, so launch with a Java 21 JDK's `java`.
- Then run `java -cp "packages/kotlin-compose/build/spec-window/lib/*" ai.factoredui.compose.render.SpecWindowKt <spec.json> [width] [height] [--data seeds.json] [--state a.b=text|json|reports:file ...] [--theme light|dark] [--title "name"] [--section <key>] [--control <port>]`.
- `--section <key>` draws the spec (`{spec_version, renderer_min, root}`) found at that top-level key of the file, so one file can hold a `screen` beside other sections, which are ignored. A key the file lacks is refused with the keys it holds: "the file has no section 'scene'; its top-level keys are projection, screen, sprites, types". Without `--section` the whole file is the spec.
- `--state` repeats. `text` binds the file's text, `json` its decoded object, and `reports` its reports keyed by id.
- `--control <port>` serves the control port on 127.0.0.1 only. Each route is a GET with these query parameters (the test `ControlPortDocTest` keeps this block equal to the routes `WindowControl` serves):

<!-- control-port-routes -->
```
/tree   id text visible depth
/get    path
/set    path value settle_ms
/click  id x y settle_ms
/wheel  x y notches settle_ms
/shot   file
```
<!-- /control-port-routes -->

Eyes:

- `/tree` returns what is drawn now, as JSON. Each node has these fields (the test `ControlPortDocTest` keeps this list equal to the fields a node carries): <!-- tree-node-fields -->`id, type, text, props, visible, enabled, action, composed, bounds, children`<!-- /tree-node-fields -->. The object returned also carries a top-level `frame`: the count of frames the screen has drawn while the control port waited for it to settle.
  - `bounds` is `{x, y, w, h}` where the node shows in the window. `composed` is `true` when the node has that place on screen. A node with no place on screen, because it is clipped wholly out of view (below the fold of a scroll, or off the window) or is not placed yet, has `"composed": false` and `"bounds": null`, while `visible` still says whether its spec shows it.
  - A node in view with no size, such as an empty `column`, is composed: its `bounds` give its place with `w` or `h` 0.
  - A list's rows appear once each, with ids such as `rows/0/row-label`.
  - `props` holds the resolved values of the props that were bindings. A bulky value appears as its shape, e.g. `"<list: 3 items>"`.
  - The same screen gives the same bytes.
- `/tree?id=<id>` returns that subtree. Any id the tree emits works, including `<list id>/empty`, an open select's `<select id>/option/<value>` and a scene part's `<scene id>/<part id>`. A part comes back as its scene lists it, with `type` `part` and the full id.
- `/tree?visible=1` leaves out hidden nodes.
- `/tree?text=<words>` answers `{ids, hits}`: `ids` lists the ids whose drawn text contains the words, and `hits` gives each as `{id, text, bounds}`.
- `/tree?depth=<n>` stops `n` levels below the node returned, so a large page's top-level structure is cheap to read. A node at the limit keeps its own fields, gives `children: []`, and says how many children it left out in `children_omitted`. With `?id=` the depth counts from that node.
- A list with no rows that draws its `emptyText` has a child node `<list id>/empty` of type `empty`, whose `text` is the drawn message. The node is there only while the list is empty.
- A `text` whose `value` binding resolved to null carries `"null": true`, so a verifier can list the bound cells that drew nothing, a dash or their `missing` text.
- A node that paints colour says which, in the values the drawing used. A `text` gives its `ink`, and its `fill` when it has a `background_ramp`. A `card`, `column` or `row` with a background gives its `fill`. Colours are `#rrggbb`, or `#rrggbbaa` when translucent.
- A `select` gives `options` (`value` and `label`) and its current `value` in `props`. It is drawn with a down arrow at its right edge, and its menu opens below it, as wide as the select. While its menu is open, the items are its children, with ids `<select id>/option/<value>`, `text`, `selected` and `bounds`. A `modal`'s children are ordinary nodes.
- A `stacked_scene` adds `scene` with these fields (the test `ControlPortDocTest` keeps this list equal to the fields a scene record carries): <!-- scene-record-fields -->`view, focus, hide_top, show_lower, y_axis, north, active_scheme, quarter_turns, zoom, pan_x, pan_y, legend, notices, parts, popup`<!-- /scene-record-fields -->.
- A `chart` adds `chart` with these fields (kept equal to the record by `ControlPortDocTest`): <!-- chart-record-fields -->`x, axes, series, hover, legend`<!-- /chart-record-fields -->. `x` is `{low, high, ticks}`, the span of the plotted rows and its labelled ticks `[{x, label}]`; `axes` lists each drawn axis as `{side, unit, label, low, high, ticks}`; `series` lists each as `{id, label, kind, axis, color, runs}` where `runs` is its unbroken stretches, each a list of `[x, value, from, to]`; `hover` is null or `{x, values: [{id, text}]}`, what the pointer is reading.
  - `quarter_turns`, `zoom`, `pan_x` and `pan_y` are the values the drawing was made with: `quarter_turns` 0 to 3, `zoom` held between 0.25 and 16.
  - Each part has `{id, type_id, level, fill, outline, value, bounds, centre, covered_by}`. `outline` is `normal`, `highlight`, `selected` or `faded`.
  - `fill` is the colour painted at the part's centre (the top face in the iso).
  - `covered_by` lists the parts drawn over that centre. When it is not empty, a pixel click there reaches the top part, not this one.
- `/get?path=a.b.c` takes a dotted path and answers its live value as JSON. A path that names no key is refused.
- Scrolled rows:
  - A row below the fold of a `scrollview` (or of a list or table inside one) is in `/tree` with its text, but has `"composed": false` and `"bounds": null` until it is scrolled into view. A table's head and rows below the fold are the same.
  - A lazy list (one with a bounded height, such as a `flex` list outside a scroll) draws only the rows in view. A row beyond them is not in `/tree` at all.
  - In both cases `/wheel` is the hand that brings the row into view.

Hands:

- `/click?id=<id>` clicks the centre of a node. A node that is not composed answers HTTP 400 "refused: '<id>' is drawn with no bounds", and a composed node with no size answers "refused: '<id>' is drawn with no size".
- `/click?id=<scene id>/<part id>` (e.g. `board/e21`) taps that part by id, even when another part covers it. The selection (and the scene's `selected` binding when it has one), highlight, popup and `on_part_tap` are the same as a real tap. `/tree` then shows the part's `outline` as `selected`, and the scene's `popup` names it.
- `/click?id=<select id>/option/<value>` picks that item, writing the binding and closing the menu. It works only while the menu is open, so click the select by id first. On a closed select it answers 400 "refused: select '<id>' is not open".
- `/click?x=&y=` is a plain pixel click. Bounds and centres are in these same units.
- An unknown id or part, or a missing parameter, is refused with HTTP 400 "refused: ...".
- `/set?path=a.b&value=<json>` writes a JSON value into the live state at a dotted path.
- `/wheel?x=&y=&notches=` scrolls whatever is under the point. Over a stacked scene whose `quarter_turns` or `zoom` is bound it zooms the scene about the point instead; a negative `notches` zooms in.
- `/shot?file=<png>` saves what the window shows.
- `/set` and `/click` change the running screen's state, as a person's input would.
- `/click`, `/set` and `/wheel` return only once the screen has settled: it has drawn a frame after the write, then a frame that changed nothing in the tree. A `/tree` read straight after shows the result, with no polling; a chosen select option's menu is already gone, and a second tap acts on the first tap's result. The body ends `settled frame=<n>`. The wait is bounded, 2000 ms by default; `settle_ms=<n>` changes it and `settle_ms=0` returns at once. When the bound is hit (for example a minimised window drawing no frames), the answer is still HTTP 200, since the write happened, and ends `unsettled after <n> ms frame=<n>`.

The loop that works:

1. Read `/tree` (or `/tree?id=`) and assert each node's `text` and `fill` against the engine's own numbers.
2. Act by id with `/click?id=` (or `/set`).
3. Read the binding back with `/get` and the screen back with `/tree`.
4. Restore what you changed with `/set`, so the next check starts from the state the window was launched with.

Example excerpt of `/tree?id=board` on the board fixture:

```json
{"id":"board","type":"scene","text":null,"props":{"hide_top":0,"scene_view":"<text: 3437 chars>","view":"plan"},"visible":true,"enabled":true,"action":null,
 "bounds":{"x":0,"y":128,"w":800,"h":772},
 "scene":{"view":"plan","focus":"all","hide_top":0,"show_lower":false,"y_axis":"up","active_scheme":null,
  "legend":[{"text":"quiet","color":"#3a7ca5"},{"text":"busy","color":"#e0a030"}, ...],"notices":[],
  "parts":[{"id":"r1","type_id":"bar","level":1,"fill":"#3a7ca5","outline":"normal","value":0.2,"bounds":{"x":24,"y":646,"w":752,"h":75},"centre":{"x":400,"y":684}}, ...],
  "popup":"Plate / p2 · 50% · busy"}}
```

## Authoring a spec

Write JSON; never HTML or canvas code.

- Every screen is a spec the Kotlin renderer draws.
- If a screen needs something the primitives cannot do, ask for a primitive or prop. Do not build a page around it.
- Source of truth, in this order: `packages/kotlin-compose-schema/.../schema/SpecNode.kt` (envelope, node, primitive names), `SpecProps.kt` (what each primitive reads from `props`), `packages/kotlin-compose/.../renderer/RenderNode.kt` (what is drawn).
- There is no JSON Schema for specs. The Kotlin types are the contract.

## Envelope and node

```json
{ "spec_version": 1, "renderer_min": 1,
  "root": { "id": "root", "type": "column", "props": {}, "children": [] } }
```

- `theme` (optional): `light` or `dark`. It sets the ink and surfaces of every node that takes them from the theme (text, buttons, sliders, the `audio` and `voice` controls) and the window's ground when the root names no `background`. It overrides the host's choice; a name it does not know is written to `renderer.error` and the host's theme is used. The stock browser host takes `?theme=dark` or `?theme=light`, else the browser's `prefers-color-scheme`, else light. A node that names its own colour keeps it. A root `background` alone does not change the theme: a dark ground with the light theme draws dark ink on it.
- `state` (optional): dotted binding paths to the values they start at, `{ "day.from": 2757 }`. The first frame already shows them; a path that already has a value (set by the host or by a person) keeps it.
- A node is `{ id, type, props, children, visible, action }`.
- `id` is unique in the spec.
- `props` values are literals, binding refs, or nested nodes.
- `visible` is a binding ref. The node is hidden when it resolves falsy.
- `action` is `{ "action": "name", "params": {} }`. It is dispatched on primary interaction.

## Primitives (closed set; the test `AgentsGuideTest` keeps this list equal to the enum)

column, row, stack, scrollview, grid, text, image, video, audio, voice, icon, divider, spacer, textinput, button, toggle, select, slider, card, list, tabs, modal, chip, scene3d, canvas, geomap, graph, scene, table, plan, volume, chart, heatmap, stat, readalong, sheet.

- There is no table and no ratio-against-a-limit widget.
- A table of the engine's views is a `table` (see Tables). Any other table is a `list` with an `itemTemplate`.

## Formatted figures

`text` props: `value`, `variant` (`heading`, `subheading`, `body` (default), `caption`, `label`), `bold` (bool), `color`, `numberOfLines`, `align` (`left` (default), `center`, `right`), `format`, `missing`, and `color_ramp` and `background_ramp` (see Colour ramps). A `center` or `right` text fills the width of its slot (its flex cell in a row, or the width its parent gives), so a column of figures lines up. In a row slot with no `flex` it keeps the width of its words, leaving the rest of the row to its flex siblings. A text with a `width` fills that width whatever its `align`. Give a table's figure cells a `flex`.

`text` prints its value as given unless it names a `format`. With a format, bind the raw number. The renderer draws the display string:

- `usd`: dollars, cents only when there are cents ("$92.37", "$248", "$5,630.49", "-$138,899.26").
- `usd_whole`: dollars rounded to the whole dollar ("-$138,899", "$1,235"), for large figures in table cells. A display profile maps a unit to it as to any format: `"units": {"usd": "usd_whole"}`.
- `usd_compact`: dollars cut to three significant figures with k, M or B ("$1.25M", "-$700k", "$950"), for axes and tight cells.
- `feet_inches`: the value is millimetres ("9′ 0 1/16″").
- `percent`: the value is a fraction (0.76 draws "76%").
- `pounds`: the value is kilograms ("22.0 lb"; whole pounds from 100 lb).
- An object carrying its own conversion: `"format": { "scale": 0.5, "decimals": 2, "suffix": " pts" }` draws the value times `scale`, rounded to `decimals` places, grouped in thousands as `usd` is, then `suffix` as written. 2469 draws "1,234.50 pts". `scale` is required. `decimals` is a whole number from 0 to 12 (default 0) and `suffix` defaults to nothing. Halves round away from zero, as the named formats round.

A number bound with no format prints as a plain figure: 12.0 draws "12", 2440.5 draws "2440.5".

What a bad or missing value draws:

- A null or absent value draws the dash "–", or the node's `missing` text (`"missing": "not measured"`, or a binding to a reason). With no format it draws the `missing` text or nothing.
- A value that is not a number draws a notice: "usd needs a number, not '92.37'". Text that looks like a number is still text.
- An unknown format name draws "unknown format 'usdd'".
- An object format that cannot be read draws a notice and no figure, even when the value is missing: "format scale needs a number, not '0.0002'" (a scale written as text, or null, NaN, infinity or a bool), "format decimals needs a whole number from 0 to 12, not '1.5'", "format suffix needs text, not '3'", "format has no key 'decimal'; it reads scale, decimals and suffix". Under an object format a non-number value draws "format needs a number, not 'abc'". A figure too large to hold its decimals exactly draws "format cannot draw 10000000000 to 12 decimals exactly".
- Never pre-format a number in the data when a format exists for it.

## Colour ramps

A ramp turns a number into a colour on a gradient:

```json
"ramp": { "stops": [[0, "#3b7dd8"], [0.5, "#e6a93a"], [1, "#b5382a"]], "over": "#5a1e8c", "no_figure": "#9aa3ab",
          "legend": [{ "at": 0, "text": "0" }, { "at": 1, "text": "full" }], "over_text": "over", "no_figure_text": "no figure" }
```

- At or below the first stop's value a number takes the first colour. Between two stops each channel (alpha too) is interpolated in sRGB. Exactly the last stop's value takes the last colour.
- Above the last stop's value a number takes `over`, which defaults to the last colour. The ramp never clamps: 1.3 on a 0 to 1 ramp is `over`.
- A null or absent value takes `no_figure` (default a neutral grey).
- `stops` needs at least two `[number, colour]` pairs with values rising. Colours are `#rrggbb` or `#rrggbbaa`.
- A ramp that breaks a rule draws a notice naming it: "ramp needs at least 2 stops, not 1", "stop values must rise: 0.5 is followed by 0.25", "stop 1 must be [value, colour] with a number and #rrggbb or #rrggbbaa". The colouring falls back to grey.
- Uses:
  - A `color_by` scale or scheme may carry `ramp` instead of `stops`. Parts take the interpolated colour of their channel value. The legend strip shows a gradient bar from the first to the last stop value, each `legend` text under its value, then a swatch for `over_text` and one for `no_figure_text`. The popup adds a legend text only when the value equals its `at`, and the over or no-figure text.
  - A `text` takes `"color_ramp": { "value": "{row.values.x}", "ramp": {...} }` for its ink, and `"background_ramp"` (same shape) to fill its cell. `value` is a binding or a number; a value that is not a number draws "color_ramp needs a number, not 'abc'" in place of the words. Over a `background_ramp` the ink stays the `color_ramp` or `color` only if it reaches 4.5:1 against the fill; otherwise it is black or white, whichever contrasts more. A filled cell fills its slot.

## Bindings

A string `"{path.to.value}"` is resolved at render time from one state map. Inside a list row template the row is `{row.field}`.

- `list`: either `children` (one node per row) or `data` plus `itemTemplate` (one template over rows). Never both; the renderer prints a red notice if you give both. `data` is a state key or a ref such as `"{row.branches}"`.
- `itemTemplate` is one node drawn once per row, with the row bound as both `{row.x}` and `{item.x}`.
- `emptyText` (text) is drawn in place of the rows when there are none. With no `emptyText` an empty list draws nothing.
- `maxItems` (whole number) draws only that many rows.
- `stacked` (bool, default false) lays the rows out in a plain column instead of a lazy list that scrolls itself. A list whose height is unbounded, as inside a `scrollview`, stacks its rows (or children) whether or not it says so, and takes the height of its content. A list with a bounded height, such as one with a `flex` in a `column` outside any scroll, or one with a `height` even inside a scroll, is a fixed pane: it is lazy and scrolls its own rows.
- `where` narrows a list's rows: `{ "field": "status", "in": ["blocked", "stuck"] }` keeps rows whose `field` (a dotted path in the row) reads as one of the `in` texts (a boolean reads `true`/`false`). `field` and `in` may be bindings, so a button can change the filter; an empty `in` keeps every row. A list of such objects keeps rows that pass all of them.
- `order` sorts the kept rows: `[{ "field": "needs_jim", "rank": ["true"] }, { "field": "status", "rank": ["blocked", "stuck"] }]` puts rows by the first key's rank, then the next; a value not in `rank` comes after those that are, and ties keep their order.
- `row_name` names the row for the template as well as `row` and `item`, so a list nested in a row can still reach the outer row: `{project.name}` inside a list that is inside the template of a list with `"row_name": "project"`. A list of plain texts has the text itself as the row (`{row}`).
- `flex` (number) on a child of a `column` or `row` gives it that share of the space left over, as a weight: height in a column, width in a row. A `column` or `row` with its own `flex` in a row or a `grid` cell is only as tall as its content, so a row or grid of flex columns of controls stays one line high per row. A `column` with a flex child fills its height. A `button` with a `flex` in a `row` fills its share, so buttons of equal flex are equally wide whatever their labels.
- `width` and `height` (numbers, dp above 0) on a child of a `column`, `row`, `stack` or `scrollview` draw it exactly that wide or that tall. In a row a `width` takes the place of `flex`, and in a column a `height` does; the flex siblings share what is left. In a scroll, whose height is unbounded, a `height` is what gives a child with no flex a height. A size of 0 or less, or one that is not a number, is ignored, and the parent shows a notice naming the child: "'chart' height must be a number of dp above 0, not '0'; it is ignored." A size is a literal number, not a binding. Other layout props: `gap` and `padding` (whole numbers), `align` (`start`, `center`, `end`, `stretch`), `justify` (`start`, `center`, `end`, `between`, `around`) and `background` (a theme token `ground`, `surface`, `ink` or `muted`, or a colour).
- A `scene` inside a `scrollview` takes the shape of its window at the available width (at least 200 tall, at most 1.5 times its width) instead of filling the height. A `height` gives it that height instead.
- A binding path starts with a letter or `_` and may then hold letters, digits, `_`, `-` and dots, so a key such as a month (`{row.values.2026-12}`) binds.
- Controls (`toggle`, `select`, `slider`, `textinput`) write their new value back to the bound path.
- A `toggle` takes `label` and `color` (the label's ink, `#rrggbb`), for a toggle on a coloured ground.
- A `stack` with `fill: true` fills the space its parent gives it, and takes a `background`. Its children sit at the top-left unless one carries `anchor`: `fill` fills the stack, `top` or `bottom` spans its width at that edge, and `end` is the right edge, the full height. A bottom panel that opens is a `sheet` node (see Sheet).
- A `select` option is `{ "label": "Zoom 2 times", "value": 2 }`; its `value` is text, a number or true/false, and is written in that type. An option is chosen when the bound value reads as the same text (2, 2.0 and "2" all choose option 2), and `/click?id=<select id>/option/2` picks it. An option with no text `label` or with any other `value` is dropped, and the select shows one notice naming each dropped option's index: "select 'zoom' dropped options 1, 3: each needs a text 'label' and a 'value' that is text, a number or true/false".
- Dense primitives take typed data, not children.
- `geomap` shows a selection from a `selected` binding (list of ids), writes it on tap, and dispatches `on_feature_tap`.
- `scene` picks a renderer by its `renderer` prop (or `view_state.renderer`, its older place), else by the zoom the view_state (`level_feet`, `quarter_turns`, `centre_mm`) is at.
- `geomap` `shade_by` colours the features that carry `values` (a feature's `{ "field": number }`, usually 0 to 1) by a weighted score: `{ "weights": { "field": number }, "minimum": number, "ramp": { "stops": [[value, colour], ...], "over": colour, "no_figure": colour } }`. Bind it (`"shade_by": "{map.shade}"`) and move a weight with a `slider`: only the colours change, nothing is drawn again from scratch. The score is the mean of the weighted fields by their weights; a field with weight 0 is ignored. A feature missing a weighted field has no score: it takes the ramp's `no_figure` colour, or is hidden when a `minimum` is set; with `min_known_share` (0 to 1, default 1) a missing field is instead left out of the mean while the known weights are at least that share of all the weights. `scale` is `value` (default: the score is shaded) or `rank` (the share of all the map's scored features below it, ties split, is shaded and tested against `minimum`, so a minimum of 0.8 keeps the top fifth). A feature whose score is under `minimum` is dimmed (`below` `dim`, the default): still drawn, in the theme's dim colour (the ground a third of the way to the ink, so it is neither the background nor a colour of a ramp that keeps off the background), with no outline, label or tap and no place in the ranked list; `below` `hide` draws nothing instead. A ramp colour, the `over` colour or `no_figure` that sits within about 40 (of 255 a channel) of the theme's background draws a notice on the map naming it. A feature without `values` keeps its own `fill`. A record that cannot be read (no weights, a negative weight, no ramp, a minimum that is not a number) draws its reason on the map.
- `geomap` `shade_out` (a binding, `"shade_out": "{map.out}"`) is where a `shade_by` map writes what it computed: `out.top` is the best features under the live score, best first, up to `shade_top` (default 20), and `out.selected` is the first selected feature that has values, or null. A row of `top` has `id`, `rank` (1 is the best of everything scored, hidden or not), `score`, `score_text`, `percentile` and `percentile_text` (in `rank` scale), `bounds` (`[west, south, east, north]` in degrees, which a `viewport` bound to `{ "bounds": ... }` frames) and `info`. `selected` has the same fields plus `parts`: one row per weighted field with `field`, `label`, `value`, `value_text`, `weight`, `contribution`, `contribution_text` and `share_text` (the part's share of the whole score as a percent with one decimal, so a small share still reads as one); the contributions sum to the score, and a field with no figure has `value` null and adds nothing. A feature's `info` (`{ "address": "text", "acres": 9.5 }`, text, numbers and booleans only) rides along with its row and card; the record's `labels` (`{ "field": "Spring likelihood" }`) name the fields in `parts`. A `viewport` bound to `{ "bounds": [west, south, east, north] }` frames that box; `margin` (above 0, up to 1, default 0.92) is the share of the free map the box may fill, and `inset_bottom` (dp) is a strip along the bottom that something else, such as a `sheet`, covers, so the box is framed in the part left free. A `list` bound to `{map.out.top}` is the ranked list; a row button whose `set_binding` writes `selected` and `viewport.bounds` from the row selects its feature and frames it. The same record and these outputs are for any node that draws things with values: a `plan` shaded by temperature per zone, a `table` of design options ranked and filtered by the same weights.
- `geomap` range filters on real numbers: a feature may carry `figures` (`{ "acres": 9.5, "drive": null }`, any number in its own unit, apart from its 0-to-1 `values`), and the `shade_by` record may carry `ranges` (`{ "acres": { "min": 10, "max": null } }`, a bound left null is open and a range with neither bound is off). A feature outside any range that is on is dimmed (or hidden under `below` `hide`) and leaves the ranked list; a feature with no number for a figure whose range is on counts as outside, and `out.unmeasured_text` says how many ("176 have no Drive to the campus"; empty when none). Bind each bound to a `slider` at `{map.shade.ranges.acres.min}`. The record's `figure_info` (`{ "acres": { "label": "Parcel acres", "unit": "acres", "decimals": 1 } }`) says each figure to a reader: `out.selected.figures` lists the figures no `parts` row already shows (`label`, `value`, `text` such as "40.0 acres"), and the record's `field_figures` (`{ "spring": "raw_spring" }`) gives each weighted field's own figure as `figure_text` in its `parts` row. The same ranges are for any node that draws things with numbers: a `plan` whose zones are dimmed outside a temperature range, and a `table` of design options dimmed over a cost limit.
- `geomap` `shade_by` scored from raw figures: give the record `figure_scaling` (`{ "spring": { "good": "high" }, "soil": { "good": "low", "best": 1, "worst": 8 } }`) and key `weights` by those figure names; each feature then scores from its `figures`, not from `values`. A figure scores 0 to 1: against its own `best` and `worst` where both are given (clamped, so no other feature can move it), otherwise from the lowest value among all the features loaded together to the highest, the good end scoring 1; a figure with no spread among the loaded features scores 1 for every one of them. The score is the weighted mean, so only the ratio of the weights matters. A feature missing a weighted figure is never dropped: `score_low` takes the missing figure at its worst end, `score_high` at its best end, and `settled` is false while they differ (`out.selected.missing` names them; `score` is the middle of the two and shades the map). The pair (`score_low`, `score_high`) is compared low first: a feature's rank is 1 plus the number of features with a strictly greater pair, so ties share a rank and the next skips (1, 1, 3), and the list is ordered by rank then feature id ascending. A feature whose bounds do not meet is drawn with a hatch over its shaded middle (in the theme's ink, or the colour the record's `unsettled_mark` gives), so a shaded middle is never read as a settled score. A feature is under `minimum` only when even its `score_high` is. `figure_info` may carry `source` and `evidence` per figure, and each `parts` row has `good`, `unit`, `source` and `evidence`. `min_known_share` and `values` are not used in this mode. The same record is for any node that ranks things by measured figures: a `plan` whose zones are shaded by a weighted comfort score, and a `table` of design options ranked by cost, weight and lead time.
- `geomap` raster layers: an entry of `layers` with `"kind": "raster"` draws map tiles under every vector layer, however the entries are ordered: `{ "id": "satellite", "kind": "raster", "url": "/tiles/satellite/[z]/[y]/[x]", "tile_size": 256, "tile_max_zoom": 19, "attribution": "Esri, Maxar", "visible": true }`. The `url` names the order of the tile's address itself with `[z]`, `[y]` and `[x]` (a provider that writes `z/x/y` is written `[z]/[x]/[y]`); square brackets because braces in a spec are taken for bindings and emptied before the layer sees them, and a template missing one of the three draws a notice naming it. The map asks for the whole zoom at or below the viewport's, held to `tile_max_zoom` (default 18): past it the last level is stretched, never asked for again; `tile_size` 512 is asked for one level up. Only the tiles in view are asked for, a tile that leaves the view stops loading, a tile that has loaded is kept by the image loader's own memory cache, and a tile that fails leaves the theme's dim colour in its place and one line on the map ("satellite: 2 map tile(s) did not load"; a failed tile is not asked for again while it stays in view). `attribution` of each shown layer is written at the bottom right. `min_zoom` and `max_zoom` hide a layer outside them like any other layer, and `layer_visibility` (or a legend entry) shows and hides it, so a basemap choice is two raster layers with one visible. The host may give the renderer its own image loader (`RenderContext.tileLoader`), which is how a test or a host with its own network rules answers tile requests. The same layer is for any map drawn over imagery: a tiled floor-plan image under the garage plan's shapes, a tiled aerial photo of the greenhouse field under its zones.

## Window size

The renderer writes the window's size class as bindings, so one spec lays out for a phone, a tablet and a desktop with `visible`: `window.class` (`compact` under 600 dp wide, `medium` from 600, `expanded` from 840), `window.is_compact`, `window.is_medium`, `window.is_expanded`, `window.is_at_least_medium`, `window.width` and `window.height` in dp. The two breakpoints are the theme's (`SpecTheme.breakpoints`).

## Actions

- `button`, `card` and tappable nodes dispatch their `action` to the host's ActionRegistry.
- Every param is resolved against the data first. Inside a list row, `"{row.ids}"` is that row's ids.
- One action is built in: `set_binding` with params `{ "path": "a.b", "value": ... }`. It writes `value` to `path` and never reaches the host.
- `set_binding` with params `{ "values": { "a.turns": 0, "a.zoom": 1 } }` writes every path in one tap, in the object's key order, each value resolved as `value` is. It refuses `values` beside `path` or `value`, an empty `values`, a `values` that is not an object, or an empty path, and then writes none of them.
- `set_binding` with params `{ "path": "ui.step", "add": 1, "min": 0, "max": 9 }` adds `add` to the number at `path` (`min`, else 0, when there is none) and keeps it between `min` and `max` when given: a next or previous button. It refuses `add` beside `value` or one that is not a number.
- `animate_binding` is built in too, with params `{ "path": "heat.hour", "from": 0, "to": 23, "step": 1, "interval_ms": 400, "loop": true, "playing": "ui.playing" }`. A tap starts the number at `path` playing: every `interval_ms` (50 or more, default 1000) it adds `step` (above 0, default 1) until it would pass `to`, then stops there, or with `loop` goes back to `from`. A second tap while it plays stops it where it is. A start from `to` without `loop` begins again at `from`. `playing` names a path that holds true while it plays, to label the button. A bad parameter is written to `renderer.error` and nothing plays.
- `visible` takes `"{ui.step}=3"` too: the node shows when the value at the path equals what follows the `=`, numbers compared as numbers. One card per step then shows only for its own step.
- A row tap changes state with it, for example a report row that picks its parts: `{ "action": "set_binding", "params": { "path": "board.picked", "value": "{row.object_ids}" } }`.
- Dotted paths reach into row maps: `{row.values.worth}` is the `worth` entry of the row's `values`.
- `set_binding` refuses an empty `path` or a missing `value`. It writes nothing to the path and writes the reason to `renderer.error`. Bind a text node to `"{renderer.error}"` to show it.
- Any other state change the screen needs belongs to the host.

## Stacked scene

A `scene` node with `"renderer": "stacked_scene"` (or `"view_state": { "renderer": "stacked_scene" }`) draws parts stacked in levels from a scene payload. Props:

- `scene_view`: the payload, bound to an object or its JSON text. A bad payload prints the reason on screen.
- `view`: `plan` (default), `iso`, `south` or `west`. The iso is a fixed isometric projection: it looks down at 35.264 degrees from an azimuth of 45 degrees, and `quarter_turns` picks which of its four aspects is shown. The plan draws a part's x toward the right. Its y runs as `y_axis` says. The south elevation looks along +y with x to the right. The west elevation looks along +x, so the y that is drawn at the top of the plan is on its left.
- `y_axis`: `up` (default) draws the largest y at the top of the plan, so the smallest y is the bottom edge. `down` draws the smallest y at the top, for a world whose rows count downward from its top edge. Under `down` the plan, the iso (which side is seen and which parts are in front) and the west elevation all turn together: the scene is drawn as if each part's y were mirrored across the window. The south elevation's left-to-right order is unchanged. Any other value draws a notice naming `up` and `down` and draws `up`. For example, a tile world with row 0 at its top edge: `"y_axis": "down"`.
- With no `y_axis` prop, the scene payload's `grid.north` decides. `"north": "row_0"` (row 0 is the plan's north edge) draws as `down`, so row 0 is at the top. With no `north` the scene draws `up`. Any other `north` draws `up` with a notice naming `row_0`. A stated `y_axis` always wins. `/tree` gives the scene's `north` and the `y_axis` it drew with.
- `focus`: `all` (default) or a whole stack level number, as a number or as text ("1"), so a `select` can write it.
- `show_lower` (bool): also shows the levels below the focus, faded. A `toggle` can write it.
- `hide_top` (whole number, as a number or as text): hides that many top levels. A `select` can write it.
- `highlight`: a binding to a list of part ids. Those parts get the heavy outline and every other part fades.
- `selected`: a binding path to a list of part ids. A tap selects the part and opens a popup naming its type, its id and, under `color_by`, its value in the active scale's `format` followed by the label of the stop the value falls in: "p2 · 32% · busy". A stop with no label adds nothing. A part with no value shows the scale's `unknown_label`, if it has one. The popup follows a switched scheme. Tapping it again or tapping empty space clears it. Unbound, the selection is kept locally.
- `on_part_tap`: an action name, dispatched with params `{ "id": "<part id>" }`.
- `quarter_turns` (whole number, as a number or as text): which of the iso's four aspects is drawn, each a quarter turn round from the last. 0 (default) looks from the smallest x and y; 1 from the smallest x and the largest y; 2 from the largest x and y; 3 from the largest x and the smallest y. It is read round the four, so 4 draws as 0 and -1 as 3. A value that is not a whole number draws the first aspect and a notice naming the scene: "scene 'board': quarter_turns must be a whole number, not '1.5'; the first aspect is drawn." The plan and the elevations ignore it.
- `zoom` (number, default 1, held between 0.25 and 16), `pan_x` and `pan_y` (numbers, default 0) frame the fitted drawing in every view. `zoom` scales it about the centre of the drawing area. `pan_x` moves it right by that share of the drawing area's width and `pan_y` down by that share of its height, so a value means the same at any window size: `"pan_x": 0.25` moves it a quarter of the width. Taps, a part's `bounds`, `centre` and `covered_by` follow the framed drawing. A zoom or pan that is not a finite number (or a zoom of 0 or less) draws the default and a notice naming the prop.
- Gestures: when `quarter_turns` or `zoom` is a binding, the drawing takes the pointer. The wheel zooms about the pointer, 1.25 times per notch, and the drawn point under the pointer stays under it. A drag with the control key held pans. In the iso a horizontal drag of at least 48 units steps `quarter_turns` one aspect in its direction, once per drag. A tap with no drag still taps a part; a drag never does. Each gesture writes a bound prop as the value it then reads (`quarter_turns` 0 to 3, `zoom` held between its bounds, a pan as a share); an unbound one is held by the scene. With neither `quarter_turns` nor `zoom` bound, the scene leaves the drag and the wheel to the page, so a scene inside a scrolling page scrolls with it. For example: `"quarter_turns": "{board.turns}", "zoom": "{board.zoom}", "pan_x": "{board.pan_x}", "pan_y": "{board.pan_y}"`.
- `color_by`: `{ "channel", "stops": [ { "up_to", "color", "label" } ], "unknown_color", "unknown_label", "format" }`. A part's value is the annotation on its footprint whose `kind` is the channel. It takes the first stop whose `up_to` it does not pass; a stop with no `up_to` takes everything above. No value, or a value no stop covers, takes `unknown_color`. Labelled stops draw a legend as a strip below the drawing. The drawing is fitted to the space left above it, so the legend never covers a part. Every legend swatch, the unknown one included, has a thin neutral outline that reads on light and dark pages, so even a white stop can be found. Without `color_by` every part is one neutral grey: the renderer holds no bands of its own.
- `color_by` as schemes: `{ "scheme": "<name>", "schemes": { "<name>": <scale>, ... } }`, where each scale is the object above with its own channel, stops, legend and format. The scene is coloured by `schemes[scheme]`, and `scheme` is usually a binding, so a `select` can switch the colouring live; the parts and the legend redraw. An absent or unbound `scheme` takes the first scheme as written. A name the schemes do not hold, or a scheme that is not text, draws every part grey and names the schemes on screen. For example:

```json
"color_by": {
  "scheme": "{board.scheme}",
  "schemes": {
    "threat": { "channel": "threat", "stops": [ { "up_to": 0.5, "color": "#2e7d32", "label": "calm" }, { "color": "#c62828", "label": "danger" } ] },
    "hp": { "channel": "hp", "stops": [ { "up_to": 0.25, "color": "#c62828", "label": "low" }, { "color": "#1565c0", "label": "healthy" } ], "format": "percent" }
  }
}
```

Notices drawn over the scene:

- A prop the renderer cannot read is named, with what it fell back to: "view 'isometric' is not plan, iso, south or west; the plan is drawn." The same holds for `focus`, `highlight`, `show_lower`, `hide_top`, `on_part_tap` and `color_by`.
- Each part is drawn from its `z_mm` up by its own `height_mm`, or its type's when the footprint states none.
- The iso, south and west drawings say "The scene states no part heights, so every part is drawn flat at its base." when no shown part has a height.
- The south and west elevations stretch heights so a low stack can be read, and say so: "Heights are drawn 2 times their true scale." The plan and iso are true to scale.
- A focus that shows no part says so.

`packages/kotlin-compose/src/desktopTest/resources/specs/stacked-board.spec.json` is a working example: the scene, level selects, a colour scale, and report rows that each highlight their parts.

## Checking a spec

- Decode with `Json { ignoreUnknownKeys = true }` into `Spec.serializer()`.
- Draw it with `RenderSpec(spec, RenderContext(initialData = ...))` in a `runComposeUiTest`.
- `RenderListChildrenTest` and `EveryPrimitiveDrawsTest` are the working examples.
- A binding that names no key renders blank. Assert the text you expect is displayed.

## Tables

A `table` draws one view from the engine's views response: `{ id, label, columns: [ { id, label, unit, kind, type, null_display } ], rows: [ { id, label, object_ids, values } ] }`. It draws a title, a header row and one row per view row, laid out like list rows (lazy in a bounded pane, stacked inside a scroll). A `table` with a `height` is a fixed pane that scrolls its own rows, inside a scroll too.

- `view`: a binding to the view object, for example `"view": "{reports.<view id>}"` with the views loaded by `--state reports=reports:<views.json>`. A bare id string is not a view: it is refused with the notice "table '<id>' has no view: bind view to the engine's view object".
- `display`: the display profile, inline or a binding so one profile serves every table: `{ "units": { "<unit>": <entry> }, "kinds": { "<kind>": <entry> } }`. An entry is a named format (`"usd"`), an object format (`{ "scale", "suffix", "decimals" }`), or `{ "format": <either>, "label": "<text>" }`.
- `display` is inherited. Any container (`column`, `row`, `stack`, `scrollview`, `grid`, `card`, `list`, `tabs`, `modal`) may carry `display`, and every `table` below it inherits it, through list rows, cards and scrolls; the screen root's `display` is the screen-wide default. The nearest container with a `display` wins for its subtree. A table's own `display` is merged over what it inherits, key by key: each of its `units` and `kinds` entries replaces the inherited entry for the same unit or kind, and every other entry is inherited. `display` on any other node is ignored. The resolution order and the notice below use the merged profile.
- `tabs`: `items` are the labels, `selectedIndex` the bound index, and one child per item. A label is never broken across lines: when every label does not fit its equal share of the width, the strip scrolls sideways with each tab as wide as its label, and the selected tab is kept in view. An arrow at either edge shows that more tabs lie that way; tapping it slides the strip without choosing a tab.
- A column's format is decided in this order: its `columns` override's `format`; else the profile's `units` entry for its `unit`; else the profile's `kinds` entry for its `kind`; else none, the plain figure. A unit with no entry falls through to the kind, so `unit: "1", kind: "ratio"` takes `kinds.ratio`. A text column (`type` or `kind` `text`) is drawn as text with no format.
- The table gives one notice, on screen and in its `/tree` `notices`, naming only what nothing covered: the units of columns drawn as plain figures because neither an override, a unit entry nor a kind entry covered them, and the kinds of such columns that have no unit. "table 'bom': no display entry for unit(s) 'kg*mm/second^2', 'joule'; drawn as plain figures". A table that covers every column gives none.
- `show_unit` (default true): the header shows the entry's unit label after the column label: the entry's `label`, else an object format's `suffix` trimmed (" lbf" shows "Force (lbf)"), else nothing (a named format such as `usd` adds nothing unless it has a `label`).
- `columns`: overrides by column id, `{ "format", "label", "hidden", "align", "width" }`. An override `label` is the whole header, as written. Numeric columns align right and others left unless `align` says otherwise. `width` (dp number) draws that column, its head and every row's cell, at that fixed width; the other columns keep sharing the rest of the row (the label column two shares, each value column one). A cell's text wraps within that width when it is longer. A `width` of 0 or less, or one that is not a number, is ignored and named in the table's one notice: "table 'bom': column 'span' width must be a number of dp above 0, not '-3'; it is ignored.".
- `title`: defaults to the view's `label`; a string replaces it and `false` hides it.
- `show_label` (default true) shows each row's label as the first column, headed `label_header` (default empty).
- `missing` (default "–") is drawn for a null value; a column's `null_display` wins over it. A null-bound cell carries `"null": true` in `/tree`.
- `empty_text` is drawn when the view has no rows, as the node `<table id>/empty`.
- `on_row_tap`: an action dispatched when a row is tapped, with params in the row's scope as list rows have: `{row.id}`, `{row.label}`, `{row.object_ids}`, `{row.values.<column>}`.
- `sort_by` (a binding, e.g. `"{air.sort_by}"`) makes the headers tappable: it holds the sorted column's id (`label` for the label column), and `sort_desc` (a binding, optional) holds true when descending. A tap on a header sorts that column ascending, a second tap flips it; the sorted header ends in " ^" or " v" (plain letters, so the mark draws in every build's default font). Numbers sort by value, text without regard to case, rows with no value stay last either way, ties keep the engine's order. Another node can write the same paths to sort the table; with no `sort_by` binding the rows stay in the engine's order. Rows are numbered in drawn order in `/tree`.
- Columns share the width by flex (the row label 2, each value 1), but a column is never narrower than its longest header word or its widest formatted figure. A header or text cell wraps only between words, and a figure never wraps. When those minimums do not fit, the table scrolls sideways, with an arrow over a fade at each edge that has more columns; tapping it slides the table. Give a column a `width` in `columns` to fix it.
- `flex` as any child of a column or row.
- `/tree` ids: the table `<id>`, its header row `<id>/head` and header cells `<id>/head/<column>` (the row label's header is `<id>/head/label`), each row `<id>/row/<i>` (zero-based) and each cell `<id>/row/<i>/label` and `<id>/row/<i>/<column>`. Cells are text nodes: they carry `text`, `null`, `ink` and `bounds`. A row with `on_row_tap` clicks by id.

```json
{ "id": "bom", "type": "table", "props": {
    "view": "{views.bom}", "display": "{display}", "label_header": "Item",
    "on_row_tap": { "action": "set_binding", "params": { "path": "board.picked", "value": "{row.object_ids}" } } } }
```

with a profile such as `{ "units": { "count": { "scale": 1, "decimals": 0 }, "usd": "usd", "usd/count": "usd", "mm": "feet_inches", "kg*mm/second^2": { "scale": 0.000224809, "suffix": " lbf", "decimals": 0 } }, "kinds": { "ratio": "percent" } }`.

A `row` with an `action` is tappable too, dispatching it like a card does.

## Scene data

The `scene` family reads the engine's scene payload (`SceneView`, read by `readSceneView`).

- Units are millimetres.
- Layers: ground, surface, footprints, instances, flows (named water in older payloads, still read), boundaries and annotations. Each carries a version.
- Every layer but annotations also carries provenance. Annotations carry a version only.
- Footprints carry `stack_level` and `z_mm`.
- Types carry an id, label, tags, `footprint_mm` and `height_mm`. Any other type key is ignored.
- Annotations carry a numeric `value`. Null means unknown, never zero.
- An absent or null key takes its default.
- A present key of the wrong type is refused with a `SceneViewFormatException` naming the key. A fraction where a whole number belongs is refused, never rounded. So are a number given as text, a non-array list, a non-object list entry and a malformed `points_mm` pair.

## Plan

A `plan` draws shapes placed in millimetres, seen from above, with the largest y at the top. It holds no vocabulary of its own: the host names every style.

- `shapes`: a list of `{ id, kind, x_mm, y_mm, ... }`. `kind` is `rect` (`width_mm` east and `depth_mm` north from its corner), `line` (to `x2_mm`, `y2_mm`), `marker` (a small square at the point) or `label` (`text`, `align` of `start`, `center` (default) or `end` about the point, and `dx_dp`, `dy_dp` to nudge it right and down).
- `styles`: style name to `{ fill, stroke, weight, dash }`. Colours are `#rrggbb` or `#rrggbbaa`, `weight` is dp, `dash` is a bool. A shape's `style` names one; a shape with no style takes the theme's ink.
- `legend`: a list of `{ label, style }`, drawn as swatches under the plan.
- `empty_text`: drawn when no shape can be drawn.
- `selected`: a binding to a list of ids (`"{selection.ids}"`). A tap picks the line or point within 14 dp of it, else the smallest rect holding it, a second tap on it or a tap on nothing clears, and the list is written to the bound path, so a `plan` and a `volume` bound to one path agree. With no binding the drawing keeps its own selection. The picked thing is outlined in the theme's ink.
- `value_ramp`: colours boxes from numbers. A box may carry `values` (a series, read at the bound `frame` index, held between the first and last) or one `value`; with `value_ramp` (`{ stops: [[value, colour], ...] }` or a name: `heat`, `cool_warm`, `viridis`, `darkening` (pale at the low end, dark at the high end, for a light page where darker reads as worse), spread over `min`..`max`) a box with a number is drawn in that ramp's colour for it, a box with none keeps its style. `unit` is printed with the legend line (minimum, gradient, maximum) drawn over the drawing's bottom left. An unreadable ramp is named in a notice.
- `highlight`: a list of box ids or style names; the boxes it names are drawn as normal and every other box is drawn as a faint ghost (still pickable). A list that names no box the volume holds changes nothing. `focus`: a list of box ids the camera frames when the volume opens, moved in until they fill 98% of the drawing's width or height; "Reset view" returns to the framing of the whole volume. A drawing is never taller than the room its parent gives it (a `height` on the node, less the "Reset view" line), and a scene as small as a stool (down to 2 cm of camera distance) is framed whole.
- `hidden`: a list of box ids that are not drawn and cannot be picked; the framing does not change when a box is hidden. `picked`: a binding the drawing writes on every tap, `[{ id, index, label }]` for each box the tap could mean, nearest to the viewer first (`label` is the box's `details` title, else its id; `[]` for a tap on nothing).
- `through`: a bound number, the index into `picked` that is picked through to. The tap sets it to 0 (the nearest) or -1 for a tap on nothing; set it from a chip (`set_binding` with `{item.index}` over a `list` of `{pick.items}`) or a step button. With `through` bound, `selected` becomes `picked[through]` (empty at -1) and every box in front of it (`picked[0 until through]`) is hidden, in addition to `hidden`. Without `through` a tap works as before, walking the candidates one by one.
- `detail_record`: a binding path the drawing writes the selected box's `details` entry to, as given (so extra fields the host puts there, such as `layers` or `checks`, reach the spec), and nothing when none or several are selected. A sheet binds `{piece.title}`, a `layers` node `{piece.layers}`, and a `list` of `stat` rows `{piece.checks}`.
- `details`: id to `{ title, sections: [{ heading, rows: [{ label, value, note }] }] }`. When given, only ids it holds can be picked, and the selected one's card is drawn under the drawing (`/tree` node `<id>/detail`); `value` null reads as a dash and `note` is a quiet line under its row.
- The drawing is fitted to the available width with a margin, and takes the height of its window (at most 1.5 times its width).
- Shapes are painted in the order given. `/tree` has a node `<plan id>/<shape id>` for each shape, with its bounds, and `<plan id>/legend/<i>` for each legend text.
- A shape that cannot be drawn (a rect with no `width_mm`, an unknown `kind`, a point that is not a number) is not drawn and the plan prints a notice naming it. A shape whose `style` is not in `styles` is drawn plain and the plan names the style.

## Volume

A `volume` draws boxes in millimetres as one solid scene the person turns, slides and zooms. Like `plan`, it holds no vocabulary: the host names every style. Millimetres are x east, y north, z up.

- `boxes`: a list of `{ id, x_mm, y_mm, z_mm, width_mm, depth_mm, height_mm, rotation_deg, pitch_deg, style, estimate }`. `x_mm`, `y_mm` is the centre of the footprint on the ground, `z_mm` the underside, and `rotation_deg` turns it anticlockwise seen from above. `pitch_deg` (default 0) tips the box about its own width axis through its centre, before it is turned, raising the far (+depth) side for a positive angle: a sheet 2000 deep tipped 30 degrees has its far edge 500 mm above its centre and its near edge 500 mm below; shading, shadows and the drawing's framing follow the tipped corners. `top_rise_mm` (default 0) lifts only the top face's far (+depth) edge by that much, keeping the underside flat, so the box is a wedge (air under a sloped roof): a box 4800 deep with `height_mm` 400 and `top_rise_mm` 1000 is 400 tall at its near edge and 1400 at its far edge; shading, shadows, framing, values and colouring follow like `pitch_deg`. `field` draws a dense scalar field on a grid of cubic cells as soft translucent splats, not one box per cell: `{ origin_mm: [x,y,z] (corner of cell 0,0,0), step_mm, counts: [ni,nj,nk], mask (run lengths, outside then inside alternating, starting outside, over cells with i fastest then j then k; omit for every cell), scale (a reading is the integer / scale, default 1), values (one list per frame, one integer per INSIDE cell in mask order, null for no reading; a null FRAME is one that has not arrived: it draws clear and the volume says "volume field: frame N is not loaded yet." while it is the one shown), style (`soft`, default, a fading disc of radius_cells; or `cells`, a solid square one step wide per cell, opacity default 1, no blending into its neighbours), radius_cells (default 1, soft only), opacity (0 to 1, default 0.5 soft, 1 cells) }`. The volume's `camera` is `orbit` (default, the user turns it) or `side` (fixed, orthographic, looking north along +y with x to the right and z up, no turning or zoom, so a field with counts [nx,1,nz] reads as an exact section). It is coloured by the volume's `value_ramp`, `min`, `max`, `unit` and `frame`, so one slider drives the field and the boxes; without `value_ramp` it is named and not drawn. It is drawn behind the boxes, so a translucent house shows it through its glazing; the mask, not the boxes, decides which cells show. A `width_mm` or `depth_mm` of 0 is a vertical plane and both 0 is a vertical edge. An `estimate` of true hatches the box and dashes its outline: the host uses it for a size it was not given.
- `styles`: style name to `{ stroke, weight, opacity }`. `opacity` (0 to 1, default 1) draws a style's faces at that alpha with their edges at full, so a glazed box shows what is inside it; it is still pickable and painted in the same far-to-near order. The body is the stroke lightened and shaded by face. `legend`: a list of `{ label, style, hatched }`; `hatched` draws the swatch hatched. `empty_text` is drawn when nothing can be drawn.
- `fill`: true makes the drawing fill the height its parent gives (a `stack` child anchored `fill`), not 1.15 times its width, and puts "Reset view" over its top-right corner; the selected card is then left to the host. `bottom_inset_dp` leaves that many dp at the bottom for a panel drawn over it.
- `lighting: "sun"` lights the faces from a sun and casts soft ground shadows from every box whose size is known. `sun`: `[east, north, up]`, the way to the sun, default `[-0.5, -0.6, 0.75]` (from the south-west, high); a vector with no height is ignored. Edges are a deeper tone of the style's `stroke`, which is the body colour. How dark a full shadow is drawn is the spec's: `shadow_opacity` on boxes' faces (0..1, default 0.32) and `ground_shadow_opacity` on the ground (default 0.25); a shadow through a box that passes light is that times its shadow strength.
- `step`: a number (usually a binding); the field `stage_field` names in each box (default `stage`) is the step it is put in place at. A box is a faint ghost until its stage, drawn with an outline in `current_color` (default `#ffd479`) at it, and drawn as normal after; a box with no `stage` stays a ghost. With no `step` every box is drawn as normal.
- `grade_mm`: the height in mm of the ground. A translucent soil plane is drawn there and a box that ends below it is drawn under the plane, seen through it; shadows fall on it. Without it the ground is at the lowest box. `grade_color` (`#rrggbb`, default `#6b5a48`) and `grade_opacity` (0 to 1, default 0.5) set the plane's tint.
- `detail_text`: a binding path the drawing writes the selected thing's card to, as lines (title, headings, `label: value` rows, notes), empty when nothing or several are selected. A `text` bound to it, with `visible` the same path, shows the tapped piece in a dock.
- `mode: "blueprint"` draws edges only (no faces or shadows) on `ground`, a colour; `lines` are `{id, from, to, style}` with `from` and `to` as `[x, y, z]` in mm, and `labels` are `{id, at, text, style}`, both styled from `styles`. A `plan` takes the same `ground`.
- `selected`: a binding to a list of ids (`"{selection.ids}"`). A tap (a press that does not move) picks the nearest box whose faces hold it, else one with an edge within 12 dp, a second tap on it or a tap on nothing clears, and the list is written to the bound path, so a `plan` and a `volume` bound to one path agree. With no binding the drawing keeps its own selection. The picked thing is outlined in the theme's ink.
- `scene` and `colour_by`: `scene` binds an engine's scene answer, `{objects: [{id, type, system, box_mm: {x, y, z, w, d, h}, fields: {name: {value, unit, source}}}], limits: {field: {low?, high?, source}}, page: {region, next}}`, with `x`, `y` the footprint centre and `z` the underside. It replaces `boxes`, `details`, `legend` and the colour range: one box per object, one detail card per object listing every field with its unit and source. `colour_by` names the field that colours the boxes through `value_ramp`; the range is that field's limit (a side the limit leaves out is the extreme read). A value outside the limit is drawn in style `outside`, a field with no value in style `unknown` (hatched, its reason in the card), a field with no limit is scaled to the range read. Both styles have defaults a spec's own `styles` overrides. A `page.next` is named in a notice; the host fetches the rest. `colour_caption` is a line of words about what the colour means and `length_unit` ("ft_in" by default, or "mm") is how the overall extents line is written; the legend names how many members are outside the limit or unknown. `box_mm.tilt` `{axis: "width", deg}` pitches a box about its own centre (other axes are named and drawn level). Without `fill` the drawing is at most 560 dp wide, so on a wide window the model fills only that box: give the window as a `stack` with `fill: true` and the volume `fill: true, anchor: "fill"`. An answer's `sun: {direction: [east, north, up]}` (toward the sun) gives the light for a spec that sets `lighting: "sun"`: face shading, ground shadows and shadows cast onto other boxes' lit faces (each clipped in the face's own plane, so sloped faces take them); no sun, a bad one, or an up of 0 or less draws it unlit with a notice. A box's `transmittance` (0 opaque, default, to 1) lightens its shadow; a scene object's comes from its `transmittance` field (`transmittance_field` names it; `light_passing_types` lists object types that should have one, and one without is named in a notice and shadowed opaque), and opaque shadows overlapping on a face are drawn once. With `colour_by`, a label over the object with the highest value names its id, type, value, unit and its `governing` text field when it has one (it replaces any `labels` the spec gives). The ground carries a north arrow (+y) beside the "N". `camera: "side"` is a side elevation (orthographic) that shows height steps; `view` names the side the camera stands on (`south` default, looking north; `east`, `north`, `west`), and the framing sizes to the span that side faces. `fit: true` frames the model by its projected corners and `fov_deg` narrows the lens (about 10 reads near-orthographic, so verticals stay vertical). An object with `box_mm: null` and `unmeasured: {field, why}` is not drawn and is named in a notice. A source `{computed}` reads in the card as "computed: <function>, which reads <inputs>", the inputs from the answer's top-level `computed_by: {function: {reads}}` (what the function reads, not the rows behind one figure).
- `details`: id to `{ title, sections: [{ heading, rows: [{ label, value, note }] }] }`. When given, only ids it holds can be picked, and the selected one's card is drawn under the drawing (`/tree` node `<id>/detail`); `value` null reads as a dash and `note` is a quiet line under its row.
- One finger or the left button turns the view; two fingers, a right-drag or Ctrl-drag slide it; a pinch or the wheel zooms. A "Reset view" line under the drawing returns to the first framing, from the south-west looking north-east.
- The drawing is at most 560 dp wide and 1.15 times its width tall. Boxes are painted far to near by their centres, so two boxes that interpenetrate may overlap wrongly.
- `/tree` has a node `<volume id>/<box id>` for each box with its projected bounds (so a drag shows as bounds that moved), `<volume id>/north`, `<volume id>/reset` and `<volume id>/legend/<i>`. A box that cannot be drawn is named in a notice and not drawn; a `style` not in `styles` is drawn plain and named.

## Chart

A `chart` draws series of numbers against a numeric x: lines, or areas stacked about zero, on a left and a right axis. It computes nothing about the data: it reads each series' value from each row by a path and draws it. The host names every series, axis and unit.

- `rows`: a list of objects, usually a binding (`"{season.steps}"`). `x`: the dotted path in each row to its x (time or any number). A row with no number at `x` is not drawn and one notice counts them. Rows are drawn in the order given.
- `window`: `{ from, to }` or `{ from, length }` (`to` is `from + length`); either bound may be missing; only rows whose x is inside it, ends included, are drawn. A `from` bound to a path with no value yet leaves every row in.
- `x` may also name date text (`"2026-12"` or `"2026-12-15"`, read from the first row that has a value there): rows are placed by month, a day as its share of the month, `window` bounds may be dates too, and the end labels and the hover read "Dec 2026". A row whose x is not such a date is not drawn and the notice counts it.
- `x_axis`: `{ every, as }`. A tick and a faint vertical line at each multiple of `every` inside the rows drawn, labelled by `as`: `number` (default), `hour_of_day` (the x modulo 24 as `03:00`), or for date x `year` (every `every` years, at January, "2027") or `month` (every `every` months, "Jan 2027"). With ticks the x end labels are not drawn; `every` that is not above zero, an `as` it does not know, or `year`/`month` over number x is named in a notice.
- `ink` and `muted`: `#rrggbb` for the axis numbers, legend and readout text and the grid (muted for the numbers), for a page whose ground the theme's ink does not suit; each defaults to the theme's.
- `series`: a list of `{ id, path, label, kind, axis, color, stack }`. `path` is the dotted path to the value in each row (`stocks.water_temperature_f`). `kind` is `line` (default) or `area`; `axis` is `left` (default) or `right`; `color` is `#rrggbb` (a series without one takes the next of the theme's eight; past the eighth the colours repeat, with the areas striped and the lines dashed, in the legend too, and each further eight coarser; `palette_round` in `/tree` counts the repeats); `label` defaults to `id`. A row with no number at a series' path breaks that series into two runs. A zero stacks on the side its neighbours are on (the nearest nonzero value before it, else after it, else above zero), so it keeps its place on the stack edge; an area that goes from above zero to below is drawn as two pieces that meet where the straight line between the two values crosses zero. A series that cannot be drawn (no id or path, a `kind` or `axis` it does not know, no number at its path in any row) is not drawn and a notice names it.
- `areas`: positive values stack upward from zero and negative values downward, in series order, among the areas on one axis with the same `stack` name (default `stack`). Each area fills the band between its stack's edges; a zero value is a band of no height. Lines are never stacked.
- `axes`: `{ left: { unit, label, format }, right: { unit, label, format } }`. `format` is any `text` format (`usd`, `usd_compact`, `percent`, the object form): the axis numbers and the hover values on that side are drawn with it, and one it cannot read is named in a notice and that side drawn plain. An axis is drawn only when a series is on its side; it spans round tick values that enclose its series (and zero when it holds an area), with `unit` and `label` printed at its top and `unit` after each value read from a series on it. `x_label` is printed before the x end values and the hover's x.
- Hover: a pointer over the drawing (or a touch pressed on it) reads the row nearest it: a crosshair, a dot on each series, and under the drawing each series' own value, not the edge it is stacked to. The legend, axes, x ticks, plotted values and the hover are in the node's `chart` field of `/tree`; the legend, axis and readout texts also carry accessibility labels `<id>/legend/<i>`, `<id>/axis/...` and `<id>/readout/...`, which are not `/tree` nodes.
- `empty_text` is drawn when no series can be drawn.
- Height: by default the drawing is 0.55 of its width, between 200 and 340 dp. With `"fill": true` it takes the height its slot gives (give the chart a `flex` in a column, as in a tab that fills the page), keeping room for the hover lines so it does not jump; in an unbounded slot such as a scroll it falls back to the width rule.

## Heatmap

A `heatmap` draws a grid of numbers as colours, one frame at a time, and knows nothing about what the numbers are. The host names the axes, the range, the ramp and the unit.

- `x`, `y`: each `{ origin, step, count, label }` (`step` above 0, `count` 1 or more), or `{ edges: [e0, e1, ..., eN], label }` for cells of unequal size: N+1 rising numbers, N cells, each drawn between its own two edges (a `count` beside `edges` is ignored). The grid has `x.count` columns and `y.count` rows; the axis end labels read `origin` and the last cell's `origin`, or the first and last edge. `label` is printed under the grid with the axis's first and last value.
- `frames`: a list of frames, each a flat row-major list of `x.count * y.count` numbers (the first `x.count` are the first row). A cell that is not a number, or missing from a short frame, is left blank, and a short or long frame is named in a notice.
- `frame`: the index of the frame drawn (usually a binding, driven by a `slider` or a `button`'s `set_binding`); it is held between the first and last frame. With no frames the node draws `empty_text`.
- Rows run down the screen from the first; `y_up: true` draws the first row at the bottom. The drawing is as wide as its parent and as tall as the axes' extents (`count * step`, or last edge minus first) make it, between half and four times as wide as tall.
- `ramp`: `{ stops: [[value, colour], ...], over, legend }` as in `scene`'s colour scale, with values in the data's units, or one of the names `heat`, `cool_warm`, `viridis` and `darkening`, which are spread over `min`..`max`. `min` and `max` (max above min) are required with a name and otherwise default to the first and last stop. A value past the last stop takes the ramp's `over` colour.
- `unit`: printed after the legend's minimum and maximum. The legend line is the minimum, a gradient bar and the maximum.
- Tags: `<id>/cells` is the grid, `<id>/legend/min`, `<id>/legend/bar`, `<id>/legend/max`, `<id>/x/first`, `<id>/x/last`, `<id>/x/label` and `<id>/y/label` the texts. The node's record in `/tree` has `text` "frame N of M" and `frame_shown` (the index drawn).

## Audio and voice

Both run only where the host gives the renderer a media engine: the browser (wasmJs) does; desktop, Android and iOS draw a notice and read back `unsupported`. The mic and speech recognition need a secure page (HTTPS or localhost). Neither works with the screen locked except playback and its lock-screen controls.

`audio` plays one stored file (an `<audio>` element, so it keeps playing with the screen locked) and hands the lock screen's controls to the page through the Media Session.

- `source`: the URL. `title`, `artist`, `album`, `artwork` (a URL): what the lock screen shows. A source that changes is opened again.
- Two-way bindings: `position` (seconds), `playing` (bool), `rate` (number), and `duration` (seconds, written when known). The node writes `position` at most twice a second while it plays and writes `playing` when the player starts, pauses, ends or is refused; a write by anything else seeks, plays, pauses or changes the rate. A `position` already held when the length is known is where it resumes. Seek to a passage with a button's `set_binding` on `position`.
- `markers`: `[{ at, label }]` in seconds, kept in time order and read back; with markers the lock screen's previous and next go to the start of the passage being heard (or the one before it, within 3 seconds of its start) and the next one; without them they seek by `seek_step` (default 15 seconds, as seekbackward and seekforward do).
- `on_position`: an action told, with `position`, `rate`, `playing`, `duration` and `reason` (`play`, `pause`, `seek`, `rate`, `ended` or `tick`) added to its params, on each of those and every `report_every` seconds of narration while it plays (default 5).
- `media_actions`: `{ <lock-screen action>: { action, params } }` for `play`, `pause`, `previoustrack`, `nexttrack`, `seekbackward`, `seekforward`, `seekto`, `stop`. A named one is dispatched instead of its default, with its params resolved then (`"position": "{book.position}"`), so a spec can make a lock-screen button a reaction such as "lost me". A name it does not know is named in a notice.
- `show_title`: false hides the on-page title; `title` is still what the lock screen shows.
- `controls`: true (default) draws a play and pause button, minus and plus `seek_step` buttons, a seek bar, the time and a rate button (0.75 to 2). Browsers start sound only after a tap, and a page that sets `playing` before one is refused: the node reads back `blocked`, writes `playing` false and says to tap play.
- `/tree` node `audio` field: `source, status, position, duration, playing, rate, markers, media_actions`; `status` is `idle`, `loading`, `ready`, `blocked`, `failed` or `unsupported`.

`voice` is one large control that captures speech.

- `mode`: `hold` (default: listens while pressed) or `toggle`. `label` (default "Hold to talk" or "Tap to talk"). `lang`.
- `capture`: `text` (default; the browser's speech recognition, which on Chrome sends the audio to the browser vendor's service) or `audio` (records and POSTs the recording to `upload_url`). Only one is used, because a phone's mic can serve one capture at a time.
- `on_capture`: an action told when listening ends with something to tell, with `text`, `confidence`, `ms`, `uploaded` and `bytes` added to its params. Listening that ends with nothing heard tells nothing.
- Bindings written: `listening` (bool) and `transcript` (the last words heard).
- `/tree` node `voice` field: `label, mode, capture, status, listening, transcript`; `status` is `ready`, `listening`, `failed` or `unsupported`, and a failure (a refused mic, no HTTPS, no recognition) is in the node's notices.

A `button` with `size: "xl"` is at least 72 dp tall with a large label, for a thumb. In the stock browser host, an action the host does not know is POSTed as `{ action, params }` (numbers and booleans kept) to `/action` beside the spec URL (`/spec.json` becomes `/action`), or to the `action` query parameter. The server's JSON answer can write bindings: `{ "set": { "pushback.guide": "…", "pushback.audio": "/x.mp3" } }` writes each path in one step, as `set_binding` with `values` does, except that a text is stored as it is and never read as a binding. An empty answer writes nothing. A status outside 200 to 299, an answer that is not a JSON object, a `set` that is not an object or has an empty path, or a server that cannot be reached writes the reason to `renderer.error` and changes nothing else. There is one route per spec: a server branches on the action name.

## Readalong, and how a primitive is kept generic

`readalong` is text whose runs light up as a number moves through their ranges. The number is any numeric binding: an audio position, a video time, a slider, a day count, a log offset. Nothing in the node knows about books or sound; a spec supplies the meaning.

- `words`: `[{ t, at, end, v?, p? }]`. `t` is the run as shown, `at` and `end` are where it starts and stops on the number line, `v` is an optional small marker label drawn before it (a verse number, a line number, a speaker), `p: true` starts a new paragraph.
- `position`: the numeric binding. The run with `at <= position < end` is lit, the previous one stays lit between runs, and none is lit before the first. The node only reads it; whatever moves the number (an `audio` node writing the same path) moves the text.
- A tap on a run writes that run's `at` to `position`, so the thing that follows the number (an `audio` node) seeks. `on_word_tap` is also told `index`, `at` and `marker` (also given as `verse`, its older name).
- `highlight_color` (a token name or `#rrggbb`; default the accent, with text chosen for contrast), `size` (sp), `follow` (default true: the lit run is kept in view; a drag pauses it until the next tap).
- It scrolls inside itself, so the page does not. Give it `flex: 1` in a column to fill the space left under fixed controls, or a `height`; with neither it is at most 420 dp tall.
- `/tree` node: `text` is the whole text, `props` carries `lit_index`, `lit_text` and `word_count`.

Examples of the same node with no book in it:

- A recipe whose steps are lit as a timer runs: runs are the steps, `position` is the timer's elapsed seconds.
- Subtitles on a `video`: runs are the cues, `position` is the video's `position`.
- A changelog read against a `slider` of dates: runs are the entries, `position` is the slider's value.

The rule for any new primitive: name it for what it does to data, not for the app that asked for it; take its vocabulary from props (labels, units, colours), never from the renderer; read and write numbers and text through bindings so another node can drive it. If a request only makes sense for one app, build the generic node and let that app's spec carry the specifics.

## Sheet

`sheet` is a bottom sheet that shows more as it opens. Put it last in a `stack` so it sits over the content (a `scene3d`, a map, a table); it takes no space of its own and touches pass through everywhere it is not.

- Children carry `slot`: `peek` (always shown), `half` (shown at half and full) or `full` (shown only at full). A child with no slot is shown at full and named in a notice.
- `stop`: `peek`, `half` or `full`. Bind it (`"stop": "{piece.stop}"`) and the sheet writes it when the reader taps the handle (peek, half, full, back to peek) or drags it; a spec can also set it, for example to `half` when something is selected. Unbound, the sheet keeps its own stop.
- `peek_height` (default 96 dp), `half_height` (default 320 dp); full is 92% of the height. `background` is a token name or `#rrggbb` (default the raised ground). The 44 dp handle is the touch target. Everything in the sheet scrolls together under the handle.
- It is always a bottom sheet. Placement by window size is the spec's: draw a `sheet` with `visible: "{window.is_compact}"` and, for a wider window, a plain `column` child of the `stack` with `anchor: "end"` and a `width`, `visible: "{window.is_at_least_medium}"`, holding the same content without slots.
- `/tree`: `props` carries `stop`; a slot that is not shown is not in the tree.

`stack` children take an `anchor`: `fill`, `top`, `bottom`, or `end` (the right edge, the full height; give the child a `width`).

## Shared bindings

A spec's `share` list names bindings the page keeps in its address and in browser storage, so a link or a later visit reopens it as it was. Each entry: `path` (the binding), `query` (the address parameter), `store` (the browser storage key), `format` (`text`, `number`, `bool` as 1 or 0, `list` of ids, or `numbers` as a comma list), `decimals` (numbers are rounded to this many places and lose trailing zeros) and `keep_empty` (an empty list is written as `name=` instead of left out).

- A `number` or `numbers` entry may carry `step`, `min` and `max`: each value snaps to the nearest multiple of `step` (halves go up), then is clamped into `min` to `max`. A value that had to be clamped is kept at the limit with a notice in `renderer.error`, never an error; snapping alone gives no notice. For example a cutoff that snaps to 5 and stays within 0 to 100 is `"step": 5, "min": 0, "max": 100`, and a weight of whole numbers from -10 to 10 is `"step": 1, "min": -10, "max": 10`; these are spec values, the renderer names neither.
- On load a value in the address wins, else a stored value fills in, else the spec's own `state` stands. A malformed value (a list id with a space or a comma gap, a number that is not one, a bool that is not 1 or 0) is ignored with a notice in `renderer.error`, and the next source is tried. An address parameter the spec does not name is ignored and left in the address.
- While the page runs a change is written back after the binding has rested a quarter of a second, with `replaceState` so Back does not step through states, and only when the text differs from the last write. Other parameters in the address stay. Storage that is blocked or refuses a write gives one notice and the page keeps drawing.
- The host supplies the address and storage as a `ShareHost` on the `RenderContext`; the browser app host and the playground ship one (`BrowserShareHost`), other hosts leave it empty and the list does nothing.
- A selection link: share the geomap's `selected` binding as a `list` and its viewport as `numbers`. Two other uses: a job board's filter (`ui.f.field`, `ui.f.in`) so a filtered view can be sent to someone; a floor plan's zoom and pan so a drawing opens where the reader left it.

A `row` may take `data` and an `itemTemplate` as a `list` does: it draws the template once per row, side by side, with the row bound as `{row.x}` and `{item.x}`. A template's `flex` may be a binding (`"flex": "{item.share}"`), so a proportional bar is a row of cells whose widths come from the data, and `background` may be too (`"{item.color}"`). With `scroll_to` bound to a number the row does not draw all its rows at once: it is one line that does not scroll by hand and brings the row at that number into view, so a chosen chip stays on screen (static `children` are not drawn then).

`on_load` is an action any node may carry in its `props`, like `on_swipe` and `on_row_tap` (`"props": { "on_load": { "action": ..., "params": ... } }`); beside `children`, outside `props`, it is dropped unread. It is dispatched once when the node appears, after shared values are restored, so its params read what the reload brought back. On the root it runs once per page load. Use it to have the engine recompute a result (a table an action fills) from shared inputs, rather than sharing the result itself.

`on_swipe` is a gesture any node may carry: `{ "left": <action>, "right": <action> }`. A horizontal drag of 48 dp or more, ending on that node, dispatches the action for its direction (left for a drag to the left); a shorter one does nothing. Either side may be left out. Use `set_binding` with `add` to step a number (`{ "path": "pick.through", "add": 1, "min": 0 }`), which keeps it in range. A node that scrolls sideways by itself takes the drag first.

A child with `visible` false takes no space in a `column` or `row`, whatever its `flex`.
## Stat

A `stat` is a card for one figure: a label, a big monospaced number, a unit and an optional status.

- `label`, `value`, `unit`: text. `value` is formatted as a `text` node formats its value (`format`, `missing`), so a figure the engine gave as null reads as the missing mark and the card is never empty.
- `status`: `pass`, `warn` or `fail` draws a bar in the status colour down the card's left edge and says the word under the figure ("Pass", "Warn", "Fail"), so colour is never the only signal. `status_text` words it differently ("Fits"). Any other status is named in a notice and the card is drawn without one.
- `fraction`: a number from 0 up (a value over its limit, 0.71 for 71%). Draws a bar under the figure, full at 1.0; past 1.0 it is full and in the fail colour. A negative one is ignored. It is how a check against a limit is drawn.
- It reads back in `/tree` as one line of `text` (`label value unit`), `props.status_shown`, `props.fraction_shown` and its `notices`.

## Serving an app in a browser (app host)

`:kotlin-compose-host:wasmJsBrowserDistribution` builds one static bundle (`index.html`, `app.js`, its `.wasm` files) under `packages/kotlin-compose-host/build/dist/wasmJs/productionExecutable`. Any app runs in the same bundle. The app serves two endpoints and the bundle compiles in nothing about it. Each release publishes the bundle at `https://jjrasche.github.io/factoredui/host/<version>/` (`index.html`, `app.js`, its `.wasm` files), so a tenant downloads a released bundle instead of building one.

- On load the page GETs `<base>/spec` and draws it. A spec that cannot be fetched or read is drawn as one line saying why.
- Every action except the built-ins (`set_binding`, `animate_binding`) is POSTed to `<base>/action` as `{ "action": name, "params": {...} }`. The answer is read as in the playground: `{ "set": { "path": value, ... } }` writes those bindings, and a refusal or unreachable server is written to `renderer.error`.
- `<base>` comes from `?base=`, else `<meta name="factoredui-base" content="...">` in `index.html`, else the page's own folder. With none, a page served at `https://app.example/` reads `https://app.example/spec`, so a reverse proxy that sends `/spec` and `/action` to the app's server and everything else to the bundle needs no setting at all.
- The spec's `share` list is kept in the address and `localStorage`; the theme follows `?theme=`, `?tokens=` and `localStorage["factoredui.theme"]` as below. The page's data arrives in the spec's `state` or in action answers.

## Page script (playground host)

The playground's wasm page puts `window.factoredUi` on the page: `setState(path, json)` writes a dotted path (a numeric segment is a list index; an index past the end grows the list with null slots; a JS object is stringified for you), `getState(path)` returns JSON text, `onChange(path, fn)` calls `fn(json)` each time the value there is replaced and returns an id, and `off(id)` stops it. `setState` returns '' when written, else why not. A state string containing `{name}` is read as a binding and comes back empty, so a URL template needs another marker. A slider writes floats (12.000000953674316): round before using one as an index.

## Theme and tokens

Every colour, size and step a node draws with comes from a theme, and a theme is a set of design tokens in the W3C Design Tokens format (DTCG): `design/dark.tokens.json` and `design/light.tokens.json` are the defaults, written by the code, and a test fails if they drift.

- Tokens: `color.ground`, `ink`, `muted`, `accent`, `on-accent`, `status.pass`, `status.warn`, `status.fail`, `series.1` to `series.8`; `elevation.surface`, `raised`, `overlay` (how far each surface steps from the ground toward the ink); `dimension.space.xs` to `xxl` and `gutter`; `dimension.radius.sm` to `xl`; `dimension.control.sm` (36), `md` (48), `lg` (56), `xl` (72); `type.display`, `heading`, `subheading`, `body`, `caption`, `label`, `mono` (DTCG typography: fontSize, fontWeight, lineHeight as a multiplier).
- Names for a colour in a spec (`background`, a text's `color`): `ground`, `surface`, `raised`, `overlay`, `ink`, `muted`, `accent`, `on_accent`, `pass`, `warn`, `fail`, or `#rrggbb`. A text `variant` is `display`, `heading`, `subheading`, `body`, `caption`, `label` or `mono`.
- A `button` is `size` `sm`, `md` (default), `lg` or `xl`: 36, 48, 56 and 72 dp, the first drawn that tall inside the platform's 48 dp touch target.
- A chart takes the series colours from `color.series` (eight, 3:1 on every ground in both themes; not all told apart by a colour-blind reader, so name the important series with a `color` or keep few) unless a series names its own.
- A user brings a theme as a DTCG file: `?tokens=<url>` or `localStorage["factoredui.theme"]` in the browser host. It declares `$extensions["ai.factoredui"].mode` (`dark` or `light`) and overrides only the tokens it names. A token with no type, the wrong type, a translucent colour, a value the renderer does not read, a text colour under 4.5:1 or a series colour under 3:1 on the ground, the surface or the raised surface, or one that would make a default colour unreadable, keeps its default; each reason is in `theme.notices`. A colour is a DTCG colour object (`colorSpace`, `components`, `hex`) or a bare hex string.

## Window size

The renderer writes the window's size class as bindings, so one spec lays out for a phone, a tablet and a desktop with `visible`: `window.class` (`compact` under 600 dp wide, `medium` from 600, `expanded` from 840), `window.is_compact`, `window.is_medium`, `window.is_expanded`, `window.is_at_least_medium`, `window.width` and `window.height` in dp. The two breakpoints (600 and 840 dp) are the theme's `breakpoints`.
## Reports data

The engine answers with its views response: `{ "views": [ { "id", "label", "columns": [ { "id", "label", "unit" } ], "rows": [ { "id", "label", "object_ids": [...], "values": { ... } } ] } ] }`. These named tables are not the stacked_scene's `view` prop. An older engine answered `{ "reports": [...] }`, which is still read; when both keys are present, `views` is used. This guide calls each table a report.

- `readReports(text)` reads it into `Report` and `ReportRow` (`ai.factoredui.compose.scene`).
- A value is a number, text or null. A text column's value is a string and binds as text; a number `format` on it draws "percent needs a number, not 'pine'". Null means the engine does not know it, never zero, and stays null.
- A value of another type, a row or column without an id, a non-object row and two reports sharing an id are refused with a `ReportsFormatException` naming where, under the key that was read (`views[0].rows[0].values.ok must be a number, text or null, not true`).
- `reportsState(reports)` keys the reports by id for the state map; each is `{ id, label, columns, rows }` and each row `{ id, label, object_ids, values }`. A row also carries `fractions` (column to number or null, never clamped: 1.3 stays 1.3), `flags` (column to text or null, such as `over` or `within`) and `limits` (column to number or null) when the engine gives them. A row without them has none of those keys. Columns carry `id`, `label` and `unit`, and `kind`, `type`, `null_display` and `bad` when the engine gives them, so a `table` bound to the state gets every column field it reads.
- Colour a cell by its fraction: `"background_ramp": { "value": "{row.fractions.use}", "ramp": {...} }`. Show a flag as text: `{row.flags.use}`. A fraction field that is not an object, or an entry that is not a number, is refused with the reader's error naming where it sits.
- A spec binds a report's rows directly: put `reportsState(...)` under `reports` and list `"data": "{reports.<id>.rows}"`, showing `{row.label}` and `{row.values.<column>}` with any text `format`. A null or absent value shows the text node's `missing`, which can itself be a binding (`"missing": "{board.unknown_reason}"`) so the reason comes from data.
- The library sums, prices and weighs nothing: totals, costs and weights are rows the host sends.
