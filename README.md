# dbpf-mcp

`dbpf-mcp` is a Kotlin/JVM Model Context Protocol (MCP) server that reads and writes SimCity 4 DBPF packages. Its tools do these jobs:

- List the entries of a package, and index a Plugins folder.
- Decode the common SC4 resource types, and export them to text or image files.
- Write new packages, or patch packages: exemplars, cohorts, LTEXT, Lua, FSH textures, Network INI resources and raw entries.
- Build, edit and render S3D models, and export them to OBJ.
- Read the NAM RUL files.
- Show which copy of a TGI wins in a Plugins folder.
- Keep a package as text files in git.

The server uses the `backend-scdbpf` adapter and runs over MCP stdio. By default it runs in [code mode](#code-mode): the client gets three tools, and scripts call the other tools.

## Install and use

1. Install Java 21 or newer, for example [Temurin](https://adoptium.net/). The launcher uses `JAVA_HOME`, or else `java` on the `PATH`.
2. Download `dbpf-mcp-<version>.zip` from [Releases](https://github.com/caspervg/dbpf-mcp/releases) and unzip it to a folder of your choice. Optionally [verify the download](#verify-a-release-download).
3. Add the server to your MCP client. The command is the launcher in the `bin` folder: `bin\mcp-server.bat` on Windows, `bin/mcp-server` on Linux and macOS.

The examples below install release `v0.2.0` to a `dbpf-mcp` folder in your home folder. Change `VERSION` to the newest release.

### Windows (PowerShell)

```powershell
winget install EclipseAdoptium.Temurin.21.JRE

$VERSION = "v0.2.0"
Invoke-WebRequest "https://github.com/caspervg/dbpf-mcp/releases/download/$VERSION/dbpf-mcp-$VERSION.zip" -OutFile dbpf-mcp.zip
Expand-Archive dbpf-mcp.zip -DestinationPath "$HOME\dbpf-mcp"

claude mcp add --scope user dbpf -- "$HOME\dbpf-mcp\bin\mcp-server.bat"
```

### Linux and macOS

```sh
# macOS: brew install --cask temurin@21
# Debian or Ubuntu: sudo apt install openjdk-21-jre-headless unzip

VERSION=v0.2.0
curl -LO "https://github.com/caspervg/dbpf-mcp/releases/download/$VERSION/dbpf-mcp-$VERSION.zip"
unzip "dbpf-mcp-$VERSION.zip" -d "$HOME/dbpf-mcp"

claude mcp add --scope user dbpf -- "$HOME/dbpf-mcp/bin/mcp-server"
```

### Other MCP clients

The last line of each example adds the server to Claude Code. Other agent CLIs use the same form. Each command adds the server for all your projects:

```sh
codex mcp add dbpf -- <launcher>
copilot mcp add dbpf -- <launcher>
pi mcp add dbpf -- <launcher>
```

Replace `<launcher>` with the full path of `bin\mcp-server.bat` or `bin/mcp-server`.

For a client with a JSON config, such as Claude Desktop, set `command` to the full path of the launcher. In JSON, write each `\` as `\\`:

```json
{
  "mcpServers": {
    "dbpf": {
      "command": "C:\\Users\\you\\dbpf-mcp\\bin\\mcp-server.bat"
    }
  }
}
```

On Linux or macOS, the command is for example `/home/you/dbpf-mcp/bin/mcp-server`.

Restart the client. Then ask it about a package, for example "Inspect `Plugins/MyLot.SC4Lot`". See [Basic use](#basic-use) for the usual workflow.

### Verify a release download

Each release ZIP has a provenance attestation. It proves that GitHub Actions built the ZIP from this repository, with [memo33/sc4-dll-actions](https://github.com/memo33/sc4-dll-actions). To check a download, run:

```sh
gh attestation verify dbpf-mcp-<version>.zip --repo caspervg/dbpf-mcp --deny-self-hosted-runners --signer-repo memo33/sc4-dll-actions --signer-digest a2b19afc2acfaf78bc23191c019955022725e514
```

The attestations are also listed at https://github.com/caspervg/dbpf-mcp/attestations.

## Code mode

By default, the server has only three tools:

- `search` finds tools by name or by words, and returns their TypeScript signatures: the argument and result types. An empty query lists all tool names.
- `execute` runs a JavaScript script in a QuickJS sandbox. The script calls the tools as functions, for example `dbpf.read_exemplar({path, tgi})`, and returns only the data that it selects.
- `execute_write` does the same, but the script can also call the tools that write files. So a client can ask for approval before each script that writes.

A script is the body of an async function. The server also accepts one function such as `async () => { ... }`, and code in a Markdown fence. Tool calls are synchronous. The result has the returned value and the `console.log` output. A failed script returns the error and its line number.

```js
const path = "C:/Plugins/640-government.dat";
const list = dbpf.list_entries({path, kindFilter: "EXEMPLAR"});
return list.entries.map(e => dbpf.read_exemplar({path, ...e.tgi}).exemplarName);
```

For the 33 exemplars of one package, a script that returns the name and the exemplar type of each returns 2 KB. The 33 `read_exemplar` results together are 440 KB.

Each script has these limits: 50 s in all (time in tool calls included), 256 MB of memory and 64 KB of returned JSON. The server stops a script only between tool calls, so a write is never cut off. The sandbox has no file or network access of its own, but a script can read and write the same files as the tools.

The server writes each script, its tool calls and its result to `~/.cache/dbpf-mcp/scripts/`, one `.js` file per script. It keeps the last 100. Open these files to see what a client ran.

To get one MCP tool for each dbpf tool, set `DBPF_MCP_CODEMODE=off`. Do this in clients that have their own code mode, such as Claude Code with `CLAUDE_CODE_EXPERIMENTAL_CODE_MODE=1`.

## Features

### Read

- List and summarize the entries of a package, with stable TGI data.
- Inspect one package. The result gives notable entries, SC4 object hints and the tools to use next.
- Build an index of a Plugins folder that stays on disk. Then search it without a new scan.
- Show which copy of a TGI wins in a Plugins folder (`resolve_tgi`). The result gives every copy in SC4 load order, the winner, and the exemplar patch cohorts that change it (`0x0062E78A` targets, for `SC4ResourceLoadingHooks.dll`). See [Load order](#load-order).
- Decode exemplars and cohorts as JSON with property names, type hints, decoded values and resource keys. As an option, the decoder also reads the parent cohorts.
- Write exemplars and cohorts as SC4 text exemplars, in the result or to a file.
- Decode SC4PATHS entries as JSON or as path text, in the result or to a file.
- Decode LTEXT, text Lua, S3D data, FSH data and image entries, and show previews of raw entries.
- Export FSH bitmap images as PNG files.
- Render S3D models with their FSH textures to PNG with the game camera (`render_s3d_png`). It can render:
  - Any zoom and rotation.
  - Sheets of all rotations and zooms.
  - A scene of several models.
  - Shaded or wireframe modes, to show the shape.
  - A night view. The renderer dims the light, then draws the night textures (instance + `0x8000`) at full brightness, as the game's decal layer does.
  - For RKT1 families, the entry that the game uses for each view.
- Export one frame of an S3D model as Wavefront OBJ with an MTL file and PNG textures (`export_s3d_obj`), for Blender and other 3D tools.
- Decode one exemplar property value (`decode_property_value`). Describe a property from the bundled registry (`describe_property`). Find property IDs by words in their name (`find_properties`).
- Explain one entry in short SC4 terms (`explain_entry`).
- Read any entry as raw bytes with previews (`read_raw_entry`). Decode a QFS/RefPack payload from base64 (`decode_qfs`).
- Read a Network INI resource from a package by TGI (`read_ini`), also when it is QFS-compressed, for example `00000000-8A5971C5-8A5993B9`.
- Read the NAM network rules: RUL0 puzzle pieces, RUL1 intersection solutions and RUL2 overrides (`read_rul0`, `read_rul1`, `read_rul2`, `check_rul2`, `search_rul`). The source is a package, for example the NAM controller, or a loose RUL text file.
  - `read_rul0` resolves pieces the way the game loads them. It sorts sections by name, and the first section of a name wins. CopyFrom copies only from an earlier piece. Then Rotate, Transpose and Translate apply. The result is in RUL0 notation.
  - `read_rul1` and `read_rul2` give the lines as written, with line numbers and the NAM source file.
  - `check_rul2` groups the lines that define the same tile pair.
  - `search_rul` finds a tile, piece or model ID in one file, or in every RUL entry of an indexed Plugins folder.
  - The results are text, filtered and paged, because the RUL2 of the NAM controller has close to a million lines.
- Read KEYCFG keyboard shortcut tables (`read_keycfg`) and mouse cursors (`read_cursor`). See [Keyboard shortcuts and cursors](#keyboard-shortcuts-and-cursors).

### Write

- `write_exemplars`: write a package with new exemplar or cohort entries and the properties you give.
  - Property types: Uint8, Uint16, Uint32, Sint32, Sint64, Float32, Bool, String and Tgi (resource key).
  - The tool gets the type of a property from the bundled SC4 property registry, or you give the type. A type that you give always wins, so custom and modded properties work.
  - The result has `warnings` when the tool got a type from the registry or a type does not match. They do not stop the write.
- `patch_exemplar`: copy an existing exemplar or cohort, set, add or remove properties, and write the copy as an override. The other properties and the parent cohort stay the same. A changed property keeps its type unless you give one. The result gives each change with its old and new value.
- `write_ltext`: write a package with new LTEXT (text for translation) entries.
- `write_lua_entry`: write a package with one text Lua entry. With `merge: true`, it patches an existing package.
- `write_fsh`: write a package with new FSH texture entries from PNG images.
  - Formats: Dxt1, Dxt3, Dxt5, A8R8G8B8, A0R8G8B8, A1R5G5B5, A0R5G6B5 and A4R4G4B4.
  - An entry can have more than one element, and you can give the mip chain.
  - Use Dxt5 for smooth alpha (overlays, decals).
- `write_raw_entries`: write bytes to any TGI without decoding. Use it for entry kinds that have no write tool of their own (KEYCFG, cursors, RUL, EFFDIR, PNG and others).
- `write_ini`: write Network INI text, exactly as given, to a TGI that you give, in a new or existing package. With `merge: true`, the other entries of the package stay, and the tool replaces the entry with the same TGI.
- `transform_s3d`: rotate one S3D model about the vertical Y axis, then scale it about the origin, then move it. The result is the only entry of a new package.
  - The rotation pivot is `"origin"` (default), `"center"` (the XZ centre of the bounding box of the model) or an `{x, z}` point.
  - The result gives the bounds of the model before and after, and warnings.
  - The tool does not change UVs, materials, topology, animation or registration points.
  - The output file must not exist. This tool never overwrites a file.
  - **Rotate True3D models only.** A pre-rendered (BAT) model has textures drawn for each camera view, and it looks wrong after a rotation.
- `build_s3d`: build an S3D model from a mesh spec in one call.
  - Parts are boxes, cylinders, prisms from a 2D outline, quads, raw triangle lists and OBJ files. Each part has a transform and a UV mapping.
  - Materials are FSH textures (the tool can encode them from PNG files) or plain colours. Plain colours get their shading from a generated brightness atlas. Alpha is opaque, cutout or blend.
  - Meshes can have keyframe animation and a minimum zoom.
  - The tool writes one entry, the five zoom models or the full RKT1 family (5 zooms x 4 rotations). It also writes the textures, and a prop exemplar based on a plain Maxis prop.
  - The tool reads back every model that it writes, to check it.
- `edit_s3d`: apply a list of operations, in order, to an existing S3D model. Then write one entry, the five zooms or the RKT1 family.
  - Operations: transform, align, change UVs, clip at planes, remove or keep meshes, remap textures, change materials, merge other models, flip the winding, and make faces double-sided.
  - A transform can mirror the model. The tool then fixes the winding.
  - One call can edit all five zoom models, or all 20 entries of an RKT1 family (`sourceVariants: "rkt1"`).
  - For a family, the tool turns each rotation back to rotation 0, applies the operations, and turns it forward again. This way BAT models keep the textures drawn for each view.

All write tools except `transform_s3d` take these arguments:

- `outputPath`: the package to write.
- `overwrite`: replace an existing file completely.
- `merge`: keep the existing entries that the request does not name, and replace or add entries by TGI.
- `compressed`: QFS-compress new entries. The default is true.

They refuse a request that has the same TGI two times.

### Package folders (text sources in git)

Keep a package as text files in git and build the `.dat` from them, as the [CAM ordinances repo](https://github.com/CAMTeam/Colossus-Addon-Mod-Ordinances) does. The layout is the one of Reader: `<Folder>/<Name> (0xGGGGGGGG-0xIIIIIIII).<ext>`. Next to each file is a `<file>.TGI` file with three hex lines (type, group, instance).

- `export_package_to_folder`: write every entry of a package to a folder.
  - Exemplars and cohorts become text exemplars (`EQZT1###` / `CQZT1###`, hex IDs) in `Exemplar/` and `Cohort/`. Each file gets the Exemplar Name as its name.
  - LTEXT becomes UTF-8 text in `LTEXT/`, with one extra line break at the end (the CAM convention).
  - Other text entries (Lua, SC4PATHS, RUL, KEYCFG, Network INI and others) keep their bytes. They get a `.lua` or `.txt` extension, so that git can diff them.
  - Binary entries (S3D, FSH, PNG and others) stay raw. Cursors go in `Cursor/`.
  - An exemplar or LTEXT becomes text only if the text converts back to the same values or bytes. If not, the tool writes the bytes unchanged and the result has a warning.
  - The folder must be empty, unless `overwrite` is true. Then the result lists the entries that are in the folder but not in the package.
- `build_package_from_folder`: the reverse.
  - Each `<file>.TGI` gives one entry.
  - Text exemplars become binary exemplars, and LTEXT `.txt` files become LTEXT entries. The tool copies all other files unchanged.
  - The tool sorts the entries by TGI and uses a fixed header date. So the same folder always gives the same bytes.

Export and then build gives the same entries. Tests:

- `EP1.dat`: 4098 entries, all byte-identical.
- A mod package with 5150 entries: all byte-identical, or with the same decoded exemplar values.

### Keyboard shortcuts and cursors

- `read_keycfg`: read a KEYCFG keyboard shortcut table (type `0xA2E3D533`) the way the game parses it. The result has one binding for each line:
  - The key, the modifiers, and the key code that the game registers.
  - The command ID and its data words.
  - The command name, if it is known. Only the city view commands have names.
  - The description in quotes.
  - `shadowedByLine` marks a binding that the game drops, because an earlier line binds the same key code.
  - `ignoredLines` lists the lines that the game rejects.
- `read_cursor`: read a mouse cursor (type `0xAA5C3144`). It is a Windows `.cur` file. The group is the bit depth that the game loads it for (1, 4, 8 or 32), and the instance is the cursor ID. The result gives the size, colour count, hotspot and bitmap header of each image.

## Tool reference

In code mode, scripts call these tools as `dbpf.<tool>(args)`.

| Area | Tools |
|---|---|
| Packages & index | `list_entries`, `summarize_package`, `inspect_package`, `explain_entry`, `index_plugins`, `index_status`, `search_index`, `resolve_tgi` |
| Exemplars & cohorts | `read_exemplar`, `read_cohort`, `read_exemplar_text`, `read_cohort_text`, `export_exemplar_text`, `export_cohort_text`, `write_exemplars`, `patch_exemplar` |
| Properties | `describe_property`, `find_properties`, `decode_property_value` |
| Text & Lua | `read_ltext`, `write_ltext`, `read_lua`, `export_lua_text`, `write_lua_entry` |
| SC4PATHS | `read_sc4paths`, `read_sc4paths_text`, `export_sc4paths_text`, `export_sc4paths_json` |
| Models | `read_s3d`, `transform_s3d`, `build_s3d`, `edit_s3d`, `render_s3d_png`, `export_s3d_obj` |
| Textures & images | `read_fsh`, `read_image_entry`, `export_fsh_png`, `write_fsh` |
| Network INI | `read_ini`, `write_ini` |
| NAM RUL files | `read_rul0`, `read_rul1`, `read_rul2`, `check_rul2`, `search_rul` |
| Raw & low-level | `read_raw_entry`, `write_raw_entries`, `decode_qfs` |
| Package folders | `export_package_to_folder`, `build_package_from_folder` |
| Keyboard & cursors | `read_keycfg`, `read_cursor` |

## Project structure

- `core-api`: models and service contracts that do not depend on a backend.
- `sc4-semantics`: TGI helpers, the property registry loader, and SC4 helpers.
- `backend-scdbpf`: the active implementation, on top of scdbpf.
- `mcp-server`: the entry point of the stdio MCP server.
- `integration-tests`: end-to-end and snapshot tests.
- `vendor/sc4-properties`: Git submodule with the source data of the SC4 property registry. The server uses its `new_properties.xml`.

## Build requirements

To build from source instead of using a release:

- JDK 21 or a compatible Java toolchain.
- The Gradle wrapper of this repository.
- A local MCP client that can start stdio servers.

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

Build a local distribution that you can install:

```sh
./gradlew :mcp-server:installDist
```

The build writes this launcher:

```text
mcp-server/build/install/mcp-server/bin/mcp-server
```

## Client setup for a source build

For a stdio MCP client, set the command to the launcher of your build:

```json
{
  "mcpServers": {
    "dbpf": {
      "command": "/absolute/path/to/dbpf-mcp/mcp-server/build/install/mcp-server/bin/mcp-server"
    }
  }
}
```

For local development, you can also start the server through Gradle:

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

Use the installed launcher for daily work. It starts faster, because it does not start Gradle.

## Basic use

Most tools work on one package file, not on a Plugins folder. Use `index_plugins` only for a search across a folder, or to find parent cohorts in other packages.

Typical workflow:

1. Run `index_plugins` on a Plugins folder, for example `~/Documents/SimCity 4/Plugins`.
2. Use `search_index` to find entries by TGI, resource kind, exemplar name, object class or property ID.
3. Use `inspect_package`, `summarize_package` or `list_entries` on one `.dat`, `.SC4Lot`, `.SC4Model` or `.SC4Desc` file.
4. Use a reader for the entry kind, for example `read_exemplar`, `read_cohort`, `read_sc4paths`, `read_fsh`, `read_s3d`, `read_ltext`, `read_lua`, `read_rul0`, `read_keycfg` or `read_cursor`.
5. To write files to disk, use an export tool: `export_exemplar_text`, `export_cohort_text`, `export_sc4paths_text`, `export_sc4paths_json`, `export_lua_text` or `export_fsh_png`.
6. To make or change a `.dat`, use a write tool: `write_exemplars`, `patch_exemplar`, `write_ltext`, `write_lua_entry`, `write_fsh` or `write_raw_entries`.
7. Use `read_ini` and `write_ini` for Network INI text in DBPF entries.
8. Use `resolve_tgi` to see which copy of an entry wins in a Plugins folder.
9. Use `export_package_to_folder` and `build_package_from_folder` to keep a package as text files in git.
10. Use `build_s3d` to make a model, `edit_s3d` to change one, and `render_s3d_png` to see it as the game shows it. To work in Blender, use `export_s3d_obj` and the `obj` part of `build_s3d`.

Give a TGI as one string:

```text
6534284A-A8434037-0C006800
```

or as separate `type`, `group` and `instance` hex values.

## Index cache

`index_plugins` writes its JSONL index files to:

```text
~/.cache/dbpf-mcp/indexes
```

`search_index` never scans the folder. If `index_status` reports files that are changed or missing, run `index_plugins` again.

## Load order

`resolve_tgi` scans the Plugins folder at each call and does not use the index. It reads only the header and the index of each DBPF file. It follows the order of the game, from the SC4 Encyclopaedia page [Plugin Loading Order](http://wiki.sc4evermore.com/plugin-loading-order) and the loader code of [sc4-dbpf-loading](https://github.com/0xC0000054/sc4-dbpf-loading):

1. All non-.dat files of the whole tree load first, then all .dat files. So a .dat file in the root wins over a .SC4Lot in a subfolder.
2. In each pass, the files of a folder load before its subfolders.
3. Names sort by their upper-case form, with the extension. `_` sorts after letters. `!`, `-` and space sort before letters.
4. If `SC4DBPFLoading.dll` is in the root, the first pass takes only `.SC4*` files and files without an extension. Without it, every file with a DBPF header loads.
5. If one file has the same TGI two times, the first copy counts. This is the scdbpf rule. It was not checked in the game.

Exemplar patches follow `SC4ResourceLoadingHooks.dll`: only the winning copy of each patch cohort (group `0xB03697D1`) counts. When more than one patch sets the same property, the game applies them in the order of its resource list. The tool cannot know that order, so the result then has a warning.

`resolve_tgi` looks at one folder only. It does not look at the Plugins folder in the install folder, or at the base .dat files (`SimCity_1.dat` and others). These load before the folder and always lose.

## Environment variables

- `DBPF_MCP_INDEX_DIR`: the folder for the `index_plugins` JSONL files. The default is `.cache/dbpf-mcp/indexes` in Java's `user.home`. On Windows that is `C:\Users\<you>\.cache\dbpf-mcp\indexes`, on macOS and Linux `~/.cache/dbpf-mcp/indexes`.
- `DBPF_MCP_CODEMODE`: `on` (default) or `off`. `off` gives one MCP tool for each dbpf tool instead of [code mode](#code-mode).
- `JAVA_HOME`: the JDK for Gradle and the installed launcher. Use a JDK that is compatible with JDK 21.
- `JAVA_OPTS`: JVM options for the installed launcher (optional).
- `GRADLE_OPTS`: JVM options when you start the server through Gradle (optional).

## Limitations

- The project is in development. The output of the tools can change.
- Only `index_plugins` and `resolve_tgi` scan a folder. All other tools take the path of one package.
- To find a parent cohort in another package, you need a current Plugins index. The tool finds only entries that are in that index.
- `render_s3d_png` uses the game camera, as SC4PIM-X and the plop thumbnail renderer do. The yaw is -22.5 degrees. The pitch is 30, 35, 40, 45 and 45 degrees for zooms 1 to 5. As in SC4PIM-X, zoom 5 has 7 pixels for each metre, and each lower zoom has half of that. It draws no shadows, night lights or terrain.
- The tools find textures by (FSH, group, instance). They look in the group of the S3D first, then in `0x1ABE787D`. Maxis models (group `0xBADB57F1`) use only `0x1ABE787D`. For textures outside the package of the model, add the game folder or the packages to `texturePaths`.
- `build_s3d`, and `edit_s3d` from one model or five zooms, make rotations 1 to 3 of an RKT1 family by turning rotation 0. This is correct for True3D models only. For a BAT family, edit all 20 entries with `sourceVariants: "rkt1"`. The prop exemplar is for plain props (ResourceKeyType0 or 1), not for state or timed props.
- An OBJ round trip keeps the geometry, the UVs and the texture instances (materials named `tex_<instance>`). It does not keep material flags or animation.
- `transform_s3d` changes one S3D entry at a time. It does not copy or change the other zoom and rotation variants, the textures or the exemplars. It does not move the registration points.
- `write_fsh` does not make mip levels. Give each mip image at its own size.
- `write_ltext` always writes UTF-16 LTEXT. The bundled scdbpf version cannot write other LTEXT formats.
- `write_ini` writes the text exactly as given. It does not parse, normalize, sort or remove duplicate Network INI rules.

## Common commands

```sh
./gradlew build
./gradlew test
./gradlew :sc4-semantics:test
./gradlew :integration-tests:test
./gradlew :mcp-server:run
./gradlew :mcp-server:installDist
```
