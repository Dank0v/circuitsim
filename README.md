# CircuitSim — A Minecraft Circuit Simulation Mod

> **This mod was built entirely with AI assistance.**

CircuitSim is a Minecraft Forge mod for version **1.20.1** that lets you build and simulate real electronic circuits inside the game. Place component blocks in the world, connect them with wires, and right-click the **Simulate Block** to run a full SPICE simulation powered by [ngspice](https://ngspice.sourceforge.io/), which comes inside the mod for Windows and Linux: there is nothing else to install.

**Non-inverting amplifier** — an op-amp circuit built from blocks and simulated live.

![Non-inverting amplifier](gifs/non_inverting.gif)

**Miller amplifier** — a two-stage Miller-compensated amplifier and its frequency response.

![Miller amplifier](gifs/miller_amp.gif)

**MOSFET output characteristics** — a DC sweep producing a transistor's I–V output curves.

![MOSFET output characteristics](gifs/mosfet_output_char.gif)

---

## Documentation

**Full documentation lives in the [Wiki](https://github.com/Dank0v/circuitsim/wiki)** — component guides, every analysis type, model-library setup, subcircuits, Monte Carlo, stability analysis, and troubleshooting.

Quick links: [Getting Started](https://github.com/Dank0v/circuitsim/wiki/Getting-Started) · [Simulate Block & Analyses](https://github.com/Dank0v/circuitsim/wiki/Simulate-Block-and-Analyses) · [Model Libraries](https://github.com/Dank0v/circuitsim/wiki/Model-Libraries) · [Troubleshooting](https://github.com/Dank0v/circuitsim/wiki/Troubleshooting)

---

## Features

- **Components** — resistors, capacitors, inductors (with tolerances), DC/SIN/PULSE voltage sources, current source, behavioral (B) sources, diode, VC switch, VCVS/VCCS/CCVS/CCCS controlled sources, transformer, transmission line
- **Transistors** — discrete NMOS/PMOS/NPN/PNP and 4-terminal IC MOSFETs with **SKY130A** PDK support
- **Built-in generic models** — leave the model name of a discrete transistor or an Amplifier empty and it simulates as a generic part, no model library needed (see [Built-in models](#built-in-models))
- **Multi-cell blocks** — op-amp **Amplifier** block and user-defined **Subcircuit** chips made from your own schematics
- **Analyses** — `.OP`, `.DC` (1D/2D), `.AC`, `.TRAN`, `.NOISE`, `.STB` loop-gain stability, temperature sweeps, parameter sweeps, and **Monte Carlo**
- **Model libraries** — HSPICE/PSpice libs plus dedicated **KiCad** and **LTspice** modes that read those tools' own model collections
- **Tools** — graph screen with cursors/FFT/histograms and CSV export, LTspice-style Measurement Builder, netlist viewer, pre-simulation circuit linter, in-world operating-point annotation on the **K** key
- **Multiplayer** — simulations run on the server; players there get the simulation and output commands of ngspice, not the ones that reach the machine (see [Multiplayer and servers](#multiplayer-and-servers))

See the [Wiki](https://github.com/Dank0v/circuitsim/wiki) for the full guides.

---

## Requirements

- Minecraft **1.20.1**
- Minecraft Forge **47.3.0**
- Java **17**

ngspice is bundled for Windows (x64) and Linux (x64 and ARM64). On macOS or any other system, install [ngspice](https://ngspice.sourceforge.io/) and put `ngspice` on your `PATH`, or set its full path as `executable` in the [settings](#settings); the mod uses that one instead.

---

## Installation
### Method 1: Just take it
1. Install **Java 17** and **Minecraft Forge 47.3.0** for Minecraft 1.20.1.
2. Grab the [Latest Release](../../releases/latest)
3. Put the mod into your Minecraft `mods/` folder

The first simulation unpacks ngspice into a `circuitsim` folder in your game folder. On Windows, when that folder's path contains non-English characters (a Cyrillic user name, say), it goes to `C:\ProgramData\CircuitSim` instead, because ngspice on Windows can't load its parts from such paths.


### Method 2: Build it yourself
1. Install **Java 17** and **Minecraft Forge 47.3.0** for Minecraft 1.20.1.
2. Clone this repository:
   ```bash
   git clone https://github.com/Dank0v/circuitsim.git
   cd circuitsim
   ```
3. Put ngspice for each platform you want in the jar into `ngspice-dist/<platform>/` (a platform left out falls back to an ngspice on `PATH`):
   ```bash
   # Windows build: repackages the official ngspice release (needs bash, curl, 7z)
   ngspice/fetch-ngspice-windows.sh ngspice-dist/windows-x86_64

   # Linux or macOS build from source (needs a C/C++ compiler and make)
   # platforms: linux-x86_64, linux-aarch64, macos-aarch64, macos-x86_64
   ngspice/build-ngspice-unix.sh linux-x86_64 ngspice-dist/linux-x86_64
   ```
   Build Linux binaries on an old distribution so they run on newer ones; the [GitHub Actions workflow](.github/workflows/build.yml) uses AlmaLinux 8 and builds the jar with the Windows and both Linux builds.
4. Build the mod using the Gradle wrapper:
   ```bash
   # Windows
   gradlew.bat build

   # Linux / Mac
   ./gradlew build
   ```
5. Find the compiled `.jar` in `build/libs/` — it will be named something like `circuitsim-x.x.x.jar`.
6. Drop that `.jar` into your Minecraft `mods/` folder.
7. Launch the game.

`build` runs the tests first (`./gradlew test` runs only them): netlists compared against `src/test/resources/golden/`, real simulations in the ngspice of `ngspice-dist/` (skipped when there is none for your platform), the server-command rules, packet splitting, the block assets, and a check that nothing a dedicated server loads reaches client-only code. After an intended change to the netlists, `./gradlew test -PupdateGolden` rewrites the expected files: review that diff before you commit it. `-PtestOutput` shows what the tests print. The GitHub Actions workflow runs the tests on Windows and both Linux platforms, each with its own ngspice, before it builds the jar.

### Settings

`config/circuitsim-common.toml` in your game folder (server folder on a dedicated server):

```toml
[ngspice]
	# "bundled" (default), "system" for the ngspice on PATH, or the full path of an ngspice executable
	executable = "bundled"
	# a simulation still running after this many seconds is stopped
	timeoutSeconds = 300

[security]
	# who may use every ngspice command and include any file: "auto" (default), "ops", "everyone" or "nobody"
	fullAccess = "auto"
	# folders, besides circuitsim/libs, that everyone may include model libraries from
	allowedLibraryDirs = []
```

The game log (`logs/latest.log`) says which ngspice is used, once, at the first simulation: `CircuitSim runs the ngspice bundled with the mod (linux-x86_64): …` or `CircuitSim runs ngspice from PATH: …`.

`fullAccess` decides who gets all of ngspice, including the commands that run programs and write files on the computer that simulates (see [Multiplayer and servers](#multiplayer-and-servers)):

| Value | Full access for |
|---|---|
| `auto` | you in single player, and the host of a LAN world; nobody on a dedicated server |
| `ops` | as `auto`, plus operators of permission level 4 |
| `everyone` | every player: only on a server where you would give each of them a shell on that computer |
| `nobody` | nobody, not even in single player |

`allowedLibraryDirs` takes full paths, e.g. `["/opt/pdk/sky130A/libs.tech"]`.

### Model library folder

Starting a world creates a `circuitsim/libs` folder in the game folder (the server folder on a dedicated server). A library path in the Simulate block that isn't a full path means a file in there:

```
vendor/opamps.lib
sky130A/libs.tech/combined/sky130.lib.spice tt
```

A world that names its libraries this way simulates on every computer that has the same files in its `circuitsim/libs`, whatever the user name or the operating system. Full paths work as before. The folder is inside the game folder, so Flatpak launchers can read it without a `flatpak override`.

### Multiplayer and servers

Simulations run where the world runs: on the server, for everyone on it. ngspice can do more than simulate: its `shell` command runs programs, and `wrdata`, `write` and `>` write files. On a server, those stay with the players who have full access (by default, nobody on a dedicated server). Everyone else:

- simulates with every analysis, the Param block, and Commands blocks made of simulation and output commands (`run`, `op`, `tran`, `ac`, `print`, `meas`, `let`, `if`, `foreach`, `alter`, …; the full list is on the [Param and Commands Blocks](https://github.com/Dank0v/circuitsim/wiki/Param-and-Commands-Blocks#on-a-server) page). Any other command, `<`/`>` redirection and backquotes are refused, with the line that caused it.
- includes model libraries from the server's `circuitsim/libs` and `allowedLibraryDirs` only.

For every player:

- One simulation at a time. A simulation still running after 3 seconds shows **Still simulating… [Cancel]** in chat; click **[Cancel]**, or type `/circuitsim cancel`.
- Blocks are used only within reach, and their settings change only where the player could build: not in spawn protection or in adventure mode. An adventure-mode player can still simulate; the settings they choose aren't saved in the block.
- The output and graphs of a simulation open only for the player who ran it (operators can open any).
- The client and the server need the same version of CircuitSim.

---

## Built-in models

A discrete **NPN**, **PNP**, **NMOS** or **PMOS**, or an **Amplifier**, whose model name is left empty uses a generic part that ships with the mod, so circuits with transistors and op-amps simulate without any model library. **View Netlist** shows the definitions.

| Part | Model name in the netlist | Behaviour |
|---|---|---|
| NPN / PNP | `CS_GENERIC_NPN` / `CS_GENERIC_PNP` | Gummel-Poon BJT, β ≈ 195 / 157 at 2 mA, V<sub>BE</sub> ≈ 0.67 V, Early voltage 100 V / 60 V |
| NMOS / PMOS | `CS_GENERIC_NMOS` / `CS_GENERIC_PMOS` | 3-pin VDMOS with body diode, threshold ±2 V, K<sub>P</sub> = 0.2 A/V², 60 V; a CMOS inverter made of the pair switches at V<sub>DD</sub>/2 |
| Amplifier | `CS_GENERIC_OPAMP` (7-pin variant: `CS_GENERIC_OPAMP7`) | 100 dB open-loop gain, 1 MHz gain-bandwidth, 1 V/µs slew rate, 10 MΩ input, 50 Ω output, output swings to within a few percent of the supply pins (split or single supply); offset pins are not modelled |

The supply pins of the generic op-amp set its output range and draw a small quiescent current, but not the load current.

---

## Example World

The repository ships with a ready-to-play save in [`example_world/`](example_world) containing pre-built example circuits — the quickest way to see the mod in action. Loading instructions and notes are in the [Example World wiki page](https://github.com/Dank0v/circuitsim/wiki/Example-World).

---

## Known Issues / TODO

- **Linux + Flatpak launchers** — the bundled ngspice runs inside the sandbox of a Flatpak launcher (Prism, etc.), but your model-library files outside it are still invisible by default, so simulations that include them fail with *"Could not find include file"*. Keep the libraries in the [model library folder](#model-library-folder), which is inside the sandbox, or give the launcher access with a `flatpak override` (and match Linux's case-sensitive filenames): [Library paths on Linux (Flatpak)](https://github.com/Dank0v/circuitsim/wiki/Library-Paths-on-Linux-%28Flatpak%29). Only if you set `executable = "system"` does the sandbox also need to see your own ngspice: [ngspice not found on Linux (Flatpak)](https://github.com/Dank0v/circuitsim/wiki/ngspice-Not-Found-on-Linux-%28Flatpak%29).

---

## License

GPL-3.0 — see [LICENSE](LICENSE).

The jar also carries [ngspice](https://ngspice.sourceforge.io/) (Modified BSD license, with some parts under LGPL, MPL and GPL; see `COPYING` next to each bundled build), and its Windows build carries libsndfile (LGPL 2.1), libsamplerate (BSD) and the LLVM OpenMP runtime, as in the official ngspice Windows package (see `THIRD-PARTY.txt`). Sources: the [ngspice releases](https://sourceforge.net/projects/ngspice/files/ng-spice-rework/) and the scripts in [`ngspice/`](ngspice).
