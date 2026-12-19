<p align="center">
  <a href="README.md">English</a> | <a href="README.ru.md">Русский</a> | <a href="CHANGELOG.md">Changelog</a>
</p>

<h1 align="center">HBM:STFR</h1>
<p align="center"><strong>Stabilizers Thermonuclear Fusion Reactor</strong></p>
<p align="center">Minecraft 1.12.2 · Forge · HBM:CE</p>

[Standalone STFR AI Workspace, scenarios and telemetry recording (Russian)](docs/workspace.ru.md)

> A fusion reactor is only as reliable as the systems keeping it contained.

A port of the STFR reactor from [jona23's TERF datapack](https://github.com/jona23EE/TERF_datapack)
to Minecraft Forge 1.12.2, integrated with HBM's Nuclear Tech Mod: Community Edition.

Build the reactor, connect its control network, manage fuel and containment, and respond
when stabilization begins to fail.

![STFR with a glowing emergency core](images/reactor-emergency.png)

[Features](#features) · [Installation](#installation) · [Getting started](#getting-started) · [Screenshots](#screenshots) · [Development](#development) · [Credits](#credits) · [Licensing](#licensing)

## Features

- **A six-stabilizer reactor.** Assemble and validate the structure with dedicated analysis tools.
- **Core and containment simulation.** Track temperature, pressure, rotation, fuel composition and shield stability.
- **A physical control network.** Connect Mainframes, monitors, breakers, alarms and ports with logic cables.
- **Fuel handling and maintenance.** Fill capsules, service stabilizers, replace lenses and manage coolant and steam.
- **Manual and automatic control.** Operate the reactor directly or use its autopilot systems.
- **Emergency protocols.** Diagnose failures, restore damaged systems and attempt recovery before containment is lost.
- **Reactive visuals and audio.** Volumetric light, surface lighting with shadows, electrical discharges, debris, music and announcements.
- **Russian and English localization**, including spoken announcements.

The port is under active development. Reactor behavior and balance may change between versions.

## Installation

| Component | Requirement |
| --- | --- |
| Minecraft | Java Edition 1.12.2 |
| Mod loader | Minecraft Forge for 1.12.2 |
| Game runtime | Java 8 |
| HBM:CE | 2.6.0.0 or later |
| MixinBooter | 10.7 or later |
| HBM:Space | Optional; 0.9.2 or later when installed |

1. Set up a Forge 1.12.2 instance.
2. Install HBM:CE, MixinBooter and the dependencies required by those mods.
3. Put the HBM:STFR release JAR in the instance's `mods` folder. For multiplayer, install HBM:STFR and its required mods on both the client and server.
4. Launch Minecraft and use the STFR creative tab or JEI to explore the available components.

HBM:Space is optional. The current beta version is `0.2.0-beta.1`.

Choose one playable JAR from `build/libs/`:

- **`hbmstfr-1.12.2-0.2.0-beta.1.jar`** — Java 8-compatible release.
- **`hbmstfr-1.12.2-0.2.0-beta.1-java21.jar`** — native Java 21 release for modpacks
  with a Java 21-compatible loader and dependencies.

Both contain the complete mod and are reobfuscated for gameplay. Install only one.
Java 21 gameplay compatibility has not yet been tested.
The `-dev`, `-dev-java21`, `-downgraded` and `-sources` artifacts are for development.

## Getting started

1. **Build and validate.** Assemble the reactor and use the structure analyzer to locate missing or incorrectly configured blocks.
2. **Connect the controls.** Set up a Mainframe and logic network with monitors, breakers, alarms and reactor ports. Redundant connections to different stabilizers matter during recovery.
3. **Prepare the supplies.** Provide fuel capsules, coolant, startup energy and a usable steam outlet. Check access hatches and containment.
4. **Confirm startup.** Follow the Mainframe diagnostics, engage the required systems and use KEY and SSTB when prompted.
5. **Watch the reactor.** Monitor operating conditions, maintain the structure and follow the recovery instructions when an alarm occurs.

This is a short orientation; the analyzer, Mainframe diagnostics, JEI recipes and in-game announcements provide the next steps.

## Screenshots

![Reactor control room](images/control-network.png)

![Reactor in operation](images/reactor-operation.png)

![Operating core close-up](images/reactor-operation-closeup.png)

Emergency sequences and reactor failures: [watch on Aloyenz's YouTube channel](https://www.youtube.com/@aloyenz).

## Cooling

Water alone supports startup. With six working stabilizers the default limit is 210,000 heat units per tick, or up to 3,134 mB of water per tick. Each unavailable stabilizer cuts both limits by one sixth. A full output tank stops heat removal through that loop.

The optional secondary loop shares two 300,000 mB tanks across the entire reactor.

1. While `OFFLINE`, right-click a connected multi-fluid port with an HBM fluid identifier for `COOLANT`, `PERFLUOROMETHYL`, `SODIUM` or `LEAD`. Connect cold supply and hot output pipes. An HBM heat exchanger can return the hot fluid to its cold form.
2. Use the Signal Modifier on a Transmitter. Flow commands adjust the target by one percentage point from 0 to 100%. The pump ramps gradually and draws HE from the Mainframe in proportion to the square of its speed.
3. Hold Heating on with a lever to preheat the loop. Sodium and lead gradually freeze as the case cools, including in `OFFLINE` while loaded. A fully blocked pipe requires electric heat. Leaks affect both loops, with secondary loss proportional to pipe passability.
4. To change fluids, shut down and turn on Drain and Heating together. Drain blocks refilling. The heater uses HE to convert remaining coolant into hot output. Extract it, wait for both tanks to empty and pipes to clear, then select another fluid. Turn off Drain to refill.

Preset Wand entries 21–23 show tank levels, circulation and heat balance in four lines each. Flow shows actual and target percentages. Use the Signal Modifier on a monitor for a 15-second graph of heat input (red) and removal (cyan). A missing secondary loop shows a warning on the balance display and allows startup.

`$SFLOW`, `$SSET` and `$SOPEN` display numbers from 0 to 100. Add a percent sign in the template if needed, e.g. `$SFLOW%`. Unlocking a capsule hides its fuel type while keeping the volume visible.

For composite cores, the reaction graph, `$CTEMP` color, `$REACT` status and alarms share the current mixture’s reaction curve. The warning starts below 80% of peak predicted power from temperature-dependent reactions and clears at 82%. Without a peak, `$REACT` reads `NO PEAK`. Case temperature limits remain independent.

Use the Signal Modifier on each Receiver face. Tank levels, flow and passability use redstone levels 0–15. Heat balance emits 1 for cooling, 8 for equilibrium, 15 for warming and 0 for no connection. Heater and drain states emit 0 or 15.

Custom entries in `coolants.json` require a cold HBM fluid ID with a 1:1 first heating step and Forge support for both fluids. HBM supplies the hot output type. `heatPerMb` sets heat absorbed per mB, `maxHeatRemovalPerTick` caps removal and `fullPowerTemperature` sets the case temperature for full output. Above the nominal D–D point, composite core heat transfer scales by the temperature ratio raised to `compositeTransferExponent`. Durations use ticks. Empty the loop before disabling its recipe.

## Composite core configuration

On first launch, the previous `config/hbmstfr.cfg` is renamed to `config/hbmstfr-legacy.cfg`. Legacy physics values remain there; shared settings are preserved in a new `hbmstfr.cfg`. Existing ONLINE reactors keep legacy physics and show a restart notice. A complete stop followed by a normal startup switches that reactor to composite physics. Reloading the world/server or recovering from an emergency does not perform this switch.

Composite reactors all use the current server catalog. Restart the server after editing these files; individual composite reactors do not need another restart. Files are validated together. Invalid data prevents startup and names the offending file/field; there is no partial fallback to defaults. Existing files are not overwritten. Bundled defaults are in [`assets/hbmstfr/config`](src/main/resources/assets/hbmstfr/config).

| File in `config/hbmstfr/` | Purpose |
| --- | --- |
| `reactor.json` | Substeps, kinetic reference amount, electricity conversion, generation/buffer limits, neutron absorption/escape and radiative losses |
| `substances.json` | Stable IDs, existing fluid bindings, names/symbols/colors, μ per mB, mass, heat capacity, pressure and flow properties |
| `reactions.json` | Reactants/products, priorities, kinetics, temperature curves, controls and energy distribution |
| `outputs.json` | Named read-only monitor selectors and formatting |
| `coolants.json` | Heat limits, HBM coolants, circulation, HE costs, freezing and leaks |

All JSON files use `schemaVersion: 1`. IDs must remain stable across saves. Custom substances and products are supported, including water. A fluid binding must name an existing HBM fluid ID (such as `WATER`) or Forge fluid registry name. Fluidless substances can be reaction products. One fluid maps to one substance. Colors accept `#RRGGBB` or RGB integers. Unknown saved substance IDs are retained so restoring their catalog entries restores access to the stored quantities.

Quantities use μ; the initial conversion remains 100000/24 μ per mB. Mass is `massPerMu`, not a displayed mole count. Temperature curves use θ = core temperature / TERF nominal temperature. The mass-action extent per second is `rateConstant * referenceAmount * product((amount/referenceAmount)^order)` multiplied by temperature and enabled control factors. `lognormal` uses `exp(-0.5*(ln(theta/peakTheta)/width)^2)` above `minimumTheta`; `none` has no temperature dependence. A reaction consumes its `reactants` coefficients per extent and creates its `products` coefficients. Orders and consumption coefficients are independent; repeated reactants appear once with their combined coefficient.

Higher priorities run first. Channels at the same priority share reactant budgets together. Products become available at the next substep. Annihilation uses fast ordinary channels with equal opposing masses, no temperature threshold and no suppression/confinement dependence. It works before plasma ignition. Antischrabidium defaults to 16 times the released energy per equal mass compared with antimatter. Neutrons have one amount and one energy pool, without fast/thermal groups. Capture removes the captured share of stored neutron energy and deposits it into the case; absorption and escape process the remaining pool.

`energy.perReaction` is in internal energy units U per extent. `distribution.core`, `case`, `neutrons` and `escape` must sum to 1. One U deposits 10000 units into the retained TERF thermal model. `hePerEnergyUnit` converts collected U to HE. `electricalEfficiency` and electrode coverage determine extraction from deposited core/case energy; energy still in neutrons or lost to escape is not collected directly. The separate legacy digamma material path remains available.

### Fusion fuels and products

The chemical plant makes thermonuclear balefire and schrabidium fuels for both standard and magnetic fuel capsules. STFR migrates its existing capsules and fillers on load, preserving volume. The original substance bindings are backed up in `substances.json.pre-products.bak`.

The shared 600,000 mB tank collects He-4, hydrogen, tritium and both residues. In `config/hbmstfr/substances.json`, `exportable` determines which vented case substances enter the tank. Hydrogen and tritium are collected even when used as fuels. Deuterium is excluded by default. Connect a pipe for each product to a multi-fluid port. The products monitor shows stored volume, inflow and outflow per component. `$PROD` shows the total volume. The alarm network sounds at 90% while online. Overflow waits for free space.

To customize chemical plant or PUREX recipes, copy `config/hbmRecipes/_stfrFusionFuels.json` or `_stfrPUREX.json` without the leading underscore. PUREX consumes 150 mB of high-performance solvent and 1000 mB of regular solvent together per 1000 mB of residue. Both recipes yield 1250 mB of He-4. Balefire residue yields 1 thermonuclear ash and 3 piles of fallout. Schrabidium residue yields 4 schrabidium nuggets, 1 solinium nugget and 2 piles of fallout.

`legacy_terf_dd` retains the original D–D rate and energy arithmetic. Its kinetics and control policy are fixed; use `mass_action` for a fully custom D reaction. The new catalog has independent defaults; it does not read balance values from the legacy file. Legacy T/He3 behavior remains in old reactors; composite reactors use the configured pair reactions. The new mixture balance is experimental; sustained 250 GHE/t is not yet a verified operating profile.

For text monitors, insert `$OUT_[NAME]`. The default names are `DEUTERIUM`, `DT_POWER` and `NEUTRONS`. For example:

```json
{
  "schemaVersion": 1,
  "outputs": {
    "DEUTERIUM": {
      "source": "substance.amount",
      "substance": "deuterium",
      "region": "core",
      "format": "compact",
      "precision": 2,
      "unit": "μ"
    }
  }
}
```

Available sources: `substance.amount`, `substance.fraction`, `substance.consumption`, `reaction.rate`, `reaction.power`, `neutron.amount`, `neutron.energy`, `core.amount`, `core.temperature`, `core.pressure`, `core.shield`, `core.power`, `case.temperature`, `case.pressure`, `reactor.generation`. Amounts are μ, consumption and reaction extents are per tick, reaction power is potential HE/t before electrode collection, and neutron energy/core power use U and U/t. Fractions are 0–1; `format: "percent"` displays them as percentages. Other formats are `compact`, `fixed`, `scientific`, with precision 0–8. Units are labels, not conversion formulas. Unknown variable names display `N/A` and are logged once. Formulas and unknown JSON fields are rejected.

### Mixture reaction screen and ignition

For composite cores, the reaction screen previews temperature-dependent power for the current inventories and controls. Only channels with all required reactants contribute. The amber line marks the highest peak; the white marker shows current temperature. Nearly equal peaks retain the previous selection to avoid flicker. The graph is a frozen-composition preview, not a guarantee of a stable operating point. Temperature-independent releases (including annihilation) appear separately as BASE. Operating temperature notices follow the selected mixture peak; legacy cores retain their original graph.

After the ignition laser, the composite core is observed for 60 ticks (three seconds by default). The renderer shows the core only when actual non-annihilation burn power is detected; neutron capture alone does not count. Opacity follows observed power relative to its observed maximum. A sustained reaction confirms ignition; an absent or dying reaction enters normal SHUTDOWN after the core has faded completely. A late collapse can add a short final fade before SHUTDOWN, avoiding an abrupt visual cut. There is no forced plasma reappearance or extinction explosion during this empty-core shutdown. Real startup faults retain priority.

`ignitionObservationTicks`, `ignitionMinimumPower` (U/t) and `ignitionRelativeMinimum` control the observation. At the end of observation, actual burn power must be positive and reach the absolute minimum. `ignitionRelativeMinimum` sets the minimum visible opacity while burning; falling below a fraction of the initial power does not reject a real reaction. A late genuine ignition is accepted. A failed startup never enters ONLINE just because KEY remains on. New voice entries are in `voicelines/voicelines.json`; audio is generated separately with `bash scripts/generate_voices.sh`.

## Development

### Build and run

Use **JDK 21** to run Gradle. HBM:STFR is compiled with Java 21, then downgraded and packaged
for Java 8. A separate native Java 21 release is also built. Development Minecraft instances run on Java 8; missing toolchains can be
provisioned through Foojay. The first build requires network access to dependency repositories.

```sh
./gradlew build
./gradlew runClient
./gradlew runServer
```

On Windows, use `gradlew.bat`. If necessary, set `JAVA_HOME` to your JDK 21 installation.
Accept the Minecraft EULA yourself before running a development server.

The playable JAR is written to `build/libs/`. The build also verifies that its class files
are compatible with Java 8. Versions are configured in [gradle.properties](gradle.properties),
and dependencies in [dependencies.gradle](dependencies.gradle).

The Java entry point is [STFR.java](src/main/java/fun/aloyenz/stfr/STFR.java).

<details>
<summary>Optional HBM:Space source checkout</summary>

```sh
git submodule update --init --recursive
```

The checkout is pinned to commit `8c6ae977d64c616504bcf45ce416ed70e4d778ad`
from `nightly-2026-09-11`. It is an API reference, not a Gradle subproject.
Dependencies for development runs are resolved separately from published artifacts.

</details>


<details>
<summary>Build artifacts</summary>

| JAR suffix | Purpose |
| --- | --- |
| No suffix | Playable, reobfuscated release with Java 8 compatibility; use this in `mods/` |
| `-java21` | Complete, reobfuscated native Java 21 release for compatible modpacks |
| `-dev` | Development mappings, Java 8 bytecode and embedded compatibility API |
| `-dev-java21` | Original Java 21 bytecode in development mappings; intermediate build output |
| `-downgraded` | Intermediate Java 8 conversion before the compatibility API is embedded |
| `-sources` | Source code and resources for developers |

Java 21 modpacks can use the native `-java21` release or the Java 8-compatible release. Install only one.

</details>

### Voice assets

```sh
bash scripts/generate_voices.sh
```

The generator checks the full RU/EN dataset and rebuilds only missing or changed recordings.
It requires `voicelines/.venv`, the packages in `voicelines/requirements.txt`, and FFmpeg.
Rebuild the mod after generating audio. See the [voice tooling guide](voicelines/README.md)
for setup, previews and pronunciation overrides.

### Lighting integration

Client light snapshots are available through `StfrClientVisuals.coreLights(partialTicks)`
and the Forge event `StfrCoreLightRenderEvent`. Adapters can use `StfrCoreLight` snapshots
and disable the built-in `renderLighting`, `renderStar` and `renderExposure` passes.
Compatibility with external shader packs is not guaranteed.

### Checks

```sh
./gradlew test
python3 scripts/test_voice_segments.py
python3 scripts/test_structure_to_json.py
python3 scripts/test_import_structure_roles.py
python3 tools/test_core_light_shader.py
```

The standalone GLSL check requires system libEGL/libGL with Mesa surfaceless support.
It does not launch Minecraft.

## Credits

| Contributor | Contribution |
| --- | --- |
| **Aloyenz** | Minecraft Forge/HBM port, integration and additional development |
| **[jona23](https://github.com/jona23EE)** | Original STFR reactor design and TERF datapack implementation |

Original project: **[TERF_datapack](https://github.com/jona23EE/TERF_datapack)**.
The reactor is being ported with the original author's permission.

HBM:STFR uses [HBM:CE](https://github.com/Warfactory-Official/Hbm-s-Nuclear-Tech-CE)
and optionally [HBM:Space](https://github.com/Warfactory-Official/Hbm-s-Nuclear-Tech-CE-Space).
The build uses [RetroFuturaGradle](https://github.com/GTNewHorizons/RetroFuturaGradle)
and [JvmDowngrader](https://github.com/unimined/JvmDowngrader).

## Licensing

HBM:STFR is licensed under the **[PolyForm Noncommercial License 1.0.0](LICENSE)**,
with jona23's approval for this port. Preserve the three attribution lines in [NOTICE](NOTICE)
when distributing the licensed software. Full contributor roles are listed in [CREDITS](CREDITS).

Third-party components and recordings retain their separate terms; see
[THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES) and [LICENSES/](LICENSES/).
The playable and source JARs include these license and attribution files.
