---
description: Build or update the HTML/JS views that show coupling-scanner results (schemaVersion 1)
---

# Show coupling-scanner results

You are building or updating the HTML templates and JavaScript that show the results of
`archtests-coupling-scanner` on a static site (for example GitLab Pages). Each project has a JSON file; the scanner's
result is embedded in it under a key the publishing tool chooses (ask if you can't find it: it is the object with
`schemaVersion` and `roots`). The JavaScript loads the JSON in the browser and fills the templates. There is no build
step and no server.

The goal of the views is **actionable feedback that reduces coupling inside a project**: what to change first, why,
and where in the code. Numbers support that; they are not the point.

## Rules for the views

- Lead with what to change: the cut of each top-level tangle and its suggestions. Metrics and tables come after.
- Show slice and class names relative to `analyzedRoot` (`orders.api`, not `com.acme.shop.orders.api`).
- Never rank or compare projects by raw counts. Compare shares: `topLevelSlicesInTangles / topLevelSlices`,
  `packagesInTangles / packages`. Raw `classPairsToCut` is fine to estimate effort within one project.
- Only compare two results with the same `schemaVersion`. If it is not `1`, show a notice that the view may be wrong.
- A missing value is "n/a", not 0. An empty list is a good result: say so ("No tangles").
- Use only libraries the existing templates already load. Charts work in plain SVG if there are none.
- Keep the page usable without JavaScript errors when a field is absent: projects may have been scanned by older
  scanner versions.

## The data (schemaVersion 1)

Top level:

- `schemaVersion`: 1 for this prompt.
- `scanner`: how the result was made. Two results are comparable only when these match; show them in small print,
  and warn when a comparison mixes different ones.
  - `version`: the scanner's version. `archunitVersion`: the ArchUnit version it read the bytecode with.
  - `config`: the settings of the scan: `roots` (given explicitly, may be empty), `rootPrefix` and `rootDepth`
    (how roots were found otherwise), `excludes` (packages left out, such as generated code), `maxEvidence` (class
    dependencies kept per edge) and `maxHubs`.
- `inputs`: the jars, wars or class directories that were scanned, each with `name` (the file or directory name),
  `classCount` (classes read from it) and `error` (why it couldn't be read, else `null`). Show inputs with an
  `error` or with `classCount` 0 as a warning: the result is then incomplete.
- `classCount`: all imported classes, including those outside every root.
- `roots`: one entry per root package (a project usually has one, `com.<company>.<project>`).

Each entry of `roots`:

- `root`: the root package as configured or found. Dependencies leaving it are ignored.
- `analyzedRoot`: where the analysis ran. When all classes of `root` sit in one sub-package (for example
  `com.acme.billing.app`), the scanner steps down into it, because otherwise there would be a single top-level
  slice and no tangles to find. Slice names are relative to `analyzedRoot`. Show it when it differs from `root`.
- `classCount`: classes inside the root.
- `nccd`: Lakos's normalized cumulative component dependency over top-level classes. Below 1 is loosely coupled,
  above 1 more coupled than a balanced tree; large projects often reach 5 to 20. Use it for the trend of one
  project across releases, not to compare projects. May be `null`.
- `summary`: the headline numbers, for overview pages that list many projects:
  - `topLevelSlices`, `topLevelTangles`, `topLevelSlicesInTangles`, `largestTopLevelTangle`
  - `packages`, `packageTangles`, `packagesInTangles`
  - `classPairsToCut`: class pairs behind the cut edges of all top-level tangles, a rough measure of the work.
- `levels`: two entries, by `level`:
  - `TOP_LEVEL`: slices are `<root>.<name>` with their sub-packages. Classes directly in the root belong to none.
    This is the architectural view: show it first.
  - `PACKAGE`: every package is its own slice. Finer; many of its tangles repeat the top-level ones. Show only the
    tangles whose `slices` differ from every top-level tangle's.
- `slices`: Martin's metrics per top-level slice.
- `hubs`: the most coupled classes.

Each entry of `levels`:

- `level`: `TOP_LEVEL` or `PACKAGE`.
- `sliceCount`: slices at this level.
- `slicesInTangles`: slices that are part of a tangle.
- `tangles`: largest first.

Each tangle:

- `slices`: slices that all reach each other through their dependencies (a strongly connected component). Every
  slice in it can be reached from every other, so none can change in isolation.
- `edges`: all dependencies between the slices of the tangle.
- `cut`: the edges to remove to break the tangle, light ones preferred. **All of them** must go; removing only
  some leaves a smaller tangle. This is the to-do list.

Each edge (in `edges` and `cut`):

- `from`, `to`: the slices.
- `weight`: distinct pairs of top-level classes behind the edge (nested classes count with theirs). This is about
  how many classes need to change to remove the edge.
- `evidence`: a few class-level dependencies behind the edge.
- `suggestions`: only on `cut` edges; empty elsewhere. Together they remove every class pair of the edge.

Each suggestion:

- `kind`: one of
  - `MOVE_ORIGIN`: the origin class belongs in the target slice (it uses that slice more than its own, and
    nothing in its own slice uses it). Move it.
  - `MOVE_TARGET`: the target class belongs in the source slice (only the source uses it). Move it.
  - `MOVE_INTERFACE`: the source depends on an interface in the target. Move the interface to the source; its
    implementations stay where they are.
  - `EXTRACT`: the target is plain data or a static utility used on both sides. Move it to a package both can
    depend on.
  - `INVERT`: the source calls behaviour of the target. Define an interface in the source for what it needs,
    implement it in the target, inject it.
- `classes`: the classes to change.
- `removes`: how many of the edge's class pairs this change removes.
- `reason`: one sentence for people, ready to show as is.
- `evidence`: one class-level dependency for each of the first pairs it removes.

Each evidence entry:

- `originClass`, `targetClass`: fully qualified class names; nested classes contain `$`.
- `description`: ArchUnit's description of the dependency. It ends with its location, e.g.
  `in (Order.java:12)`, which you can strip because the next two fields hold it.
- `sourceFile`: the source file name from the bytecode, without directories. May be `null`.
- `line`: the line number; `0` means the dependency belongs to the class itself (supertype, field type, method
  signature) rather than to a statement. Show the file without a line then.

Each entry of `slices`:

- `slice`, `classCount`
- `afferent` (Ca): classes elsewhere in the root that use the slice.
- `efferent` (Ce): classes of the slice that use other slices.
- `instability`: Ce / (Ca + Ce), from 0 (only used) to 1 (only using).
- `abstractness`: interfaces and abstract classes / all classes.
- `distance`: |abstractness + instability - 1|, from the "main sequence". High distance with low instability and
  low abstractness is the zone of pain: concrete code many others use, where every change ripples out. High
  distance with high instability and high abstractness is the zone of uselessness: abstractions nobody uses.

Each entry of `hubs`:

- `className`, `fanIn` (distinct classes that use it), `fanOut` (distinct classes it uses).
- `usedBySlices`: users per top-level slice, most first; the root itself appears under the root's name. Users that
  cluster by slice show how a class could be split.

## Views to build

1. **Overview** (one row per project, from `summary`): share of top-level slices in tangles, largest tangle,
   `classPairsToCut`, share of packages in tangles, `nccd`. Sort by the share in tangles. Link to the project page.
2. **Project page, first screen**: one sentence per root ("2 of 7 top-level slices are tangled; 3 class pairs to
   cut"), then the top-level tangles. For each tangle, the cut edges with their suggestions as a checklist: kind
   as a label, `reason`, the classes, and the evidence as `file:line` plus the shortened description.
3. **Tangle graph**: the slices of one tangle as nodes, `edges` as arrows with thickness by `weight`, `cut` edges
   drawn dashed in a warning color. A force layout or a circle is enough for up to 15 nodes; above that, show the
   table only.
4. **Main sequence chart**: `slices` as points, x = `instability`, y = `abstractness`, size by `classCount`, the
   line from (0, 1) to (1, 0), and the two zones shaded. Label points with their short names.
5. **Hubs table**: `className`, `fanIn`, `fanOut`, and `usedBySlices` as a small stacked bar.
6. **Package tangles**: collapsed by default, same layout as the top-level tangles, only those that differ.
