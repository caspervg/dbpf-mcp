# dbpf-mcp

`dbpf-mcp` is a Kotlin/JVM Model Context Protocol server for reading and writing SimCity 4 DBPF packages. It exposes tools for listing package entries, indexing Plugins folders, decoding common SC4 resource types, exporting decoded resources to text or image files, and creating/patching new DBPF packages (exemplars, cohorts, LTEXT, Lua, FSH textures, Network INI resources, and raw entries). It can also build, edit and render S3D models, and export them to OBJ.

The server currently uses the `backend-scdbpf` adapter and runs over MCP stdio.

## Features

### Read

- List and summarize DBPF package entries with stable TGI metadata.
- Inspect one package for notable entries, SC4 object hints, and recommended next tools.
- Build a persistent metadata index for a Plugins folder, then search it without rescanning.
- Show which copy of a TGI wins in a Plugins folder (`resolve_tgi`): every copy in SC4 load order, the winner, and the exemplar patch cohorts (`0x0062E78A` targets, for `SC4ResourceLoadingHooks.dll`) that change it. See [Load order](#load-order).
- Decode exemplars and cohorts as semantic JSON with property names, type hints, decoded values, resource keys, and optional parent cohort resolution.
- Render exemplars and cohorts as canonical SC4 text-exemplar syntax, either in-memory or exported to disk.
- Decode SC4PATHS entries as JSON or canonical path text, either in-memory or exported to disk.
- Decode LTEXT, text Lua, S3D metadata, FSH metadata, image entries, and raw entry previews.
- Export selected FSH bitmap images as PNG files.
- Render S3D models with their FSH textures to PNG with the game camera (`render_s3d_png`): any zoom and rotation, sheets of all rotations and zooms, a scene of several models, shaded or wireframe modes to show shape, and a night view (dimmed light, then the night textures at instance + `0x8000` at full brightness, as the game's decal layer). RKT1 families draw the entry the game uses for each view.
- Export one frame of an S3D model as Wavefront OBJ with an MTL file and PNG textures (`export_s3d_obj`), for Blender and other 3D tools.
- Decode individual exemplar property values for quick property interpretation, and describe properties from the bundled registry (`describe_property`).
- Explain a single entry in concise SC4 terms (`explain_entry`).
- Read any entry as raw bytes with previews (`read_raw_entry`), and decode standalone QFS/RefPack payloads from base64 (`decode_qfs`).
- Read a Network INI resource (`read_ini`) from a DBPF package by TGI, including QFS-compressed entries such as `00000000-8A5971C5-8A5993B9`.

### Write

- `write_exemplars`: create a DBPF package with new exemplar/cohort entries and caller-specified properties (Uint8/16/32, Sint32/64, Float32, Bool, String, and Tgi resource-key triplets). Property type can be inferred from the bundled SC4 property registry or declared explicitly (an explicit type always overrides the registry, so custom/modded properties are supported). Optional non-fatal `warnings` surface inferred/mismatched types.
- `patch_exemplar`: copy an existing exemplar or cohort with some properties set, added or removed, and write it as an override. Other properties and the parent cohort stay the same. A changed property keeps its type unless you give one. Returns each change with its old and new values.
- `read_rul0`, `read_rul1`, `read_rul2`, `check_rul2`, `search_rul`: NAM network rules (RUL0 puzzle pieces, RUL1 intersection solutions, RUL2 overrides), from a DBPF package such as the NAM controller or from a loose RUL text file. `read_rul0` resolves pieces the way the game loads them (sections sorted by name, first of a name wins, CopyFrom only from an earlier piece, then Rotate/Transpose/Translate) and returns them in RUL0 notation. RUL1/RUL2 lines come back as written, with line numbers and the NAM source file. `check_rul2` groups lines that define the same tile pair. `search_rul` finds a tile, piece or model ID in one file or in every RUL entry of an indexed Plugins folder. Results are text, filtered and paged, because the NAM controller's RUL2 has close to a million lines.
- `write_ltext`: create a DBPF package with new LTEXT (localizable text) entries.
- `write_lua_entry`: create a package with one text Lua entry, or explicitly patch an existing package with `merge: true`.
- `write_fsh`: create a DBPF package with new FSH texture entries encoded from PNG images. Supports Dxt1, Dxt3, Dxt5, A8R8G8B8, A0R8G8B8, A1R5G5B5, A0R5G6B5, A4R4G4B4, multiple elements per entry, and caller-supplied mip chains. Use Dxt5 for smooth alpha (overlays, decals).
- `write_raw_entries`: write arbitrary bytes to any TGI with no format decoding, for entry kinds without a dedicated encoder (KEYCFG, cursors, RUL, EFFDIR, PNG, etc.).
- `write_ini`: install exact Network INI text at a caller-specified TGI in a new or existing DBPF package. `merge: true` preserves unrelated package entries and replaces the matching TGI.
- `transform_s3d`: rotate one S3D model about the vertical Y axis, then scale it about the origin, then translate it, and write the result as the only entry in a new package. The rotation pivot can be `"origin"` (default), `"center"` (XZ centre of the model's bounding box) or an explicit `{x, z}` point. The result reports the model's bounds before and after, plus warnings. UVs, materials, topology, animation and registration points are not changed. The output file must not exist yet; this tool never overwrites. **Rotation is only valid for True3D models:** pre-rendered (BAT/view-based) models have textures baked for each camera view and will look wrong when rotated.
- `build_s3d`: build an S3D model from a mesh spec in one call. Parts are boxes, cylinders, prisms from a 2D outline, quads, raw triangle lists and OBJ files; each has a transform and UV mapping. Materials are FSH textures (optionally encoded from PNG files) or plain colours shaded through a generated brightness atlas, with opaque, cutout or blend alpha. Meshes can have keyframe animation and a minimum zoom. It can write one entry, the five zoom models or the full RKT1 family (5 zooms x 4 rotations), the textures, and a prop exemplar after Maxis' plain prop. Every written model is read back to check it.
- `edit_s3d`: apply an ordered list of operations to an existing S3D model and write one entry, the five zooms or the RKT1 family: transform (with mirroring; the winding is fixed), align, UV changes, clip at planes, remove or keep meshes, remap textures, change materials, merge other models, flip winding and double-sided. It can edit all five zoom models, or all 20 entries of an RKT1 family (`sourceVariants: "rkt1"`), in one call. For a family, each rotation is turned back to rotation 0 for the ops and then forward again, so BAT models keep the textures drawn for each view.

Apart from `transform_s3d`, package creation tools accept `outputPath`, `overwrite` (replace an existing file entirely), and `merge` (keep existing entries not addressed by the request and replace/append by TGI). They also accept `compressed` (QFS-compress new entries, default true) and reject duplicate TGIs within one request.

### Package folders (text sources in git)

Keep a package as text files in git and build the `.dat` from them, as the [CAM ordinances repo](https://github.com/CAMTeam/Colossus-Addon-Mod-Ordinances) does. The layout is the Reader one: `<Folder>/<Name> (0xGGGGGGGG-0xIIIIIIII).<ext>`, and next to each file a `<file>.TGI` file with three hex lines (type, group, instance).

- `export_package_to_folder`: write every entry of a package to a folder.
  - Exemplars and cohorts become text exemplars (`EQZT1###` / `CQZT1###`, hex IDs) in `Exemplar/` and `Cohort/`, named after their Exemplar Name.
  - LTEXT becomes UTF-8 text in `LTEXT/`, with one extra line break at the end (the CAM convention).
  - Other text entries (Lua, SC4PATHS, RUL, KEYCFG, Network INI, ...) keep their bytes, with a `.lua` or `.txt` extension, so git can diff them.
  - Binary entries (S3D, FSH, PNG, ...) stay raw.
  - An exemplar or LTEXT goes out as text only if the text converts back to the same values or bytes. Otherwise its bytes are written unchanged and the result warns.
  - The folder must be empty, unless `overwrite` is true. Then the result lists entries that are in the folder but not in the package.
- `build_package_from_folder`: the reverse. Every `<file>.TGI` gives one entry. Text exemplars become binary exemplars, LTEXT `.txt` files become LTEXT entries, and all other files are copied unchanged. Entries are sorted by TGI and the header date is fixed, so the same folder gives the same bytes.

Export then build gives the same entries: tested on `EP1.dat` (4098 entries, all byte-identical) and on a 5150-entry mod package (all byte-identical or with the same decoded exemplar values).

Keyboard shortcuts and cursors:

- `read_keycfg`: read a KEYCFG keyboard shortcut table (type `0xA2E3D533`) the way the game parses it. Returns one binding per line: key, modifiers, the key code the game registers, command ID and data words, the command name where it is known (city view commands), and the quoted description. It marks a binding that the game drops because an earlier line binds the same key, and lists lines that the game rejects.
- `read_cursor`: read a mouse cursor (type `0xAA5C3144`), which is a Windows `.cur` file. The group is the bit depth the game loads it for (1, 4, 8 or 32) and the instance is the cursor ID. Returns each image's size, colour count, hotspot and bitmap header. Export folders put cursors in `Cursor/`.

## Tool reference

| Area | Tools |
|---|---|
| Packages & index | `list_entries`, `summarize_package`, `inspect_package`, `explain_entry`, `index_plugins`, `index_status`, `search_index`, `resolve_tgi` |
| Exemplars & cohorts | `read_exemplar`, `read_cohort`, `read_exemplar_text`, `read_cohort_text`, `export_exemplar_text`, `export_cohort_text`, `write_exemplars` |
| Properties | `describe_property`, `decode_property_value` |
| Text & Lua | `read_ltext`, `write_ltext`, `read_lua`, `export_lua_text`, `write_lua_entry` |
| SC4PATHS | `read_sc4paths`, `read_sc4paths_text`, `export_sc4paths_text`, `export_sc4paths_json` |
| Models | `read_s3d`, `transform_s3d`, `build_s3d`, `edit_s3d`, `render_s3d_png`, `export_s3d_obj` |
| Textures & images | `read_fsh`, `read_image_entry`, `export_fsh_png`, `write_fsh` |
| Network INI | `read_ini`, `write_ini` |
| Raw & low-level | `read_raw_entry`, `write_raw_entries`, `decode_qfs` |
| Package folders | `export_package_to_folder`, `build_package_from_folder` |
| Keyboard & cursors | `read_keycfg`, `read_cursor` |

## Project structure

- `core-api`: backend-agnostic models and service contracts.
- `sc4-semantics`: TGI helpers, property registry loading, and SC4 semantic helpers.
- `backend-scdbpf`: active scdbpf-backed implementation.
- `mcp-server`: stdio MCP server entrypoint.
- `integration-tests`: end-to-end and snapshot-style tests.
- `vendor/sc4-properties`: Git submodule containing SC4 property registry source data.

## Requirements

- JDK 21 or a compatible Java toolchain.
- The Gradle wrapper from this repository.
- A local MCP client that can launch stdio servers.

## Build & test

From the repository root:

```sh
./gradlew build
./gradlew test
```

Run only the MCP server module:

```sh
./gradlew :mcp-server:run
```

Build an installable local distribution:

```sh
./gradlew :mcp-server:installDist
```

The generated launcher is:

```text
mcp-server/build/install/mcp-server/bin/mcp-server
```

## Client setup

For a stdio MCP client, configure the command to point at the installed launcher:

```json
{
  "mcpServers": {
    "dbpf": {
      "command": "/absolute/path/to/dbpf-mcp/mcp-server/build/install/mcp-server/bin/mcp-server"
    }
  }
}
```

For quick local development, you can also launch through Gradle:

```json
{
  "mcpServers": {
    "dbpf": {
      "command": "/absolute/path/to/dbpf-mcp/gradlew",
      "args": ["-p", "/absolute/path/to/dbpf-mcp", ":mcp-server:run"]
    }
  }
}
```

The installed launcher is preferred for day-to-day use because it avoids Gradle startup overhead.

## Basic use

Most tools operate on one DBPF package file, not a Plugins folder. Use `index_plugins` only when you want folder-wide search or cross-package parent cohort lookup.

Typical workflow:

1. Use `index_plugins` with a Plugins folder path, for example `~/Documents/SimCity 4/Plugins`.
2. Use `search_index` to find candidate entries by TGI, resource kind, exemplar name, object class, or property ID.
3. Use `inspect_package`, `summarize_package`, or `list_entries` on a specific `.dat`, `.SC4Lot`, `.SC4Model`, or `.SC4Desc` file.
4. Use focused readers such as `read_exemplar`, `read_cohort`, `read_sc4paths`, `read_fsh`, `read_s3d`, `read_ltext`, or `read_lua`.
5. Use export tools such as `export_exemplar_text`, `export_cohort_text`, `export_sc4paths_text`, `export_sc4paths_json`, `export_lua_text`, or `export_fsh_png` when you want files written to disk.
6. Use write tools such as `write_exemplars`, `patch_exemplar`, `write_ltext`, `write_lua_entry`, `write_fsh`, or `write_raw_entries` to create or update a `.dat`.
7. Use `read_ini` / `write_ini` for Network INI text stored directly in DBPF entries.
8. Use `build_s3d` to make a model, `edit_s3d` to change one, and `render_s3d_png` to check how it looks in game. Use `export_s3d_obj` and the `obj` part of `build_s3d` to go through Blender.

TGI arguments can be supplied either as one string:

```text
6534284A-A8434037-0C006800
```

or as separate `type`, `group`, and `instance` hex values.

## Index cache

`index_plugins` writes persistent JSONL metadata under:

```text
~/.cache/dbpf-mcp/indexes
```

`search_index` never recursively scans the folder. If `index_status` reports stale or missing files, run `index_plugins` again.

## Load order

`resolve_tgi` scans the Plugins folder on each call and does not use the index. It reads only the header and index of each DBPF file. It follows the order of the game, from the SC4 Encyclopaedia page [Plugin Loading Order](http://wiki.sc4evermore.com/plugin-loading-order) and the loader code of [sc4-dbpf-loading](https://github.com/0xC0000054/sc4-dbpf-loading):

1. All non-.dat files of the whole tree load first, then all .dat files. A .dat file in the root wins over a .SC4Lot in a subfolder.
2. In each pass, a folder's own files load before its subfolders.
3. Names sort by their upper-case form, extension included. `_` sorts after letters; `!`, `-` and space sort before them.
4. If `SC4DBPFLoading.dll` is in the root, the first pass takes only `.SC4*` files and files without an extension. Without it, any file with a DBPF header loads.
5. If one file has the same TGI twice, the first copy counts (scdbpf rule, not checked in game).

Exemplar patches follow `SC4ResourceLoadingHooks.dll`: only the winning copy of each patch cohort (group `0xB03697D1`) counts. When several patches set the same property, the game applies them in its resource list order, which the tool cannot predict. The result then has a warning.

`resolve_tgi` covers one folder. It does not look at the Plugins folder in the install folder or at the base .dat files (`SimCity_1.dat` and others), which load before it and always lose.

## Environment variables

- `DBPF_MCP_INDEX_DIR`: overrides the directory used for persistent `index_plugins` JSONL cache files. By default, dbpf-mcp uses Java's `user.home` and appends `.cache/dbpf-mcp/indexes`. On Windows this is typically `C:\Users\<you>\.cache\dbpf-mcp\indexes`; on macOS/Linux this is typically `~/.cache/dbpf-mcp/indexes`.
- `JAVA_HOME`: selects the JDK used by Gradle and the installed server launcher. Use a JDK 21-compatible installation.
- `JAVA_OPTS`: optional JVM options used by the installed server launcher.
- `GRADLE_OPTS`: optional JVM options used when launching through Gradle.

## Limitations

- This is still in development. Tool output schemas may still evolve.
- Folder-wide scanning happens only through `index_plugins` and `resolve_tgi`; other tools expect one DBPF package path.
- Cross-package parent cohort resolution requires a current Plugins index and is limited to entries present in that index.
- `render_s3d_png` uses the game camera: yaw -22.5 degrees and pitch 30, 35, 40, 45, 45 degrees for zooms 1 to 5, as SC4PIM-X and the plop thumbnail renderer. The pixel scale halves per zoom from 7 pixels per metre at zoom 5, as in SC4PIM-X. It draws no shadows, night lights or terrain.
- Textures are found by (FSH, group, instance): the S3D's own group, then `0x1ABE787D`; Maxis models (group `0xBADB57F1`) use `0x1ABE787D` only. Add the game folder or packages to `texturePaths` for textures outside the model's package.
- `build_s3d`, and `edit_s3d` from one model or five zooms, make rotations 1 to 3 of an RKT1 family by turning rotation 0, which is right for True3D models only. For a BAT family, edit all 20 entries with `sourceVariants: "rkt1"`. The prop exemplar covers plain props (ResourceKeyType0 or 1), not state or timed props.
- OBJ round trips keep geometry, UVs and texture instances (materials named `tex_<instance>`), not material flags or animation.
- `transform_s3d` transforms one S3D entry at a time: other zoom/rotation variants, textures and exemplars are not copied or updated, and registration points are not transformed.
- `write_fsh` cannot encode Dxt5 (the bundled scdbpf version only supports Dxt5 decode) and does not generate mip levels automatically; callers must supply each mip image pre-downscaled.
- `write_ltext` always encodes UTF-16 LTEXT; other LTEXT formats are not selectable in the bundled scdbpf version.
- `write_ini` stores the supplied text exactly; it does not parse, normalize, reorder, or deduplicate Network INI rules.

## Common commands

```sh
./gradlew build
./gradlew test
./gradlew :sc4-semantics:test
./gradlew :integration-tests:test
./gradlew :mcp-server:run
./gradlew :mcp-server:installDist
```
