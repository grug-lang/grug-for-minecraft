# grug for Minecraft · ![Coverage](https://img.shields.io/badge/coverage-100%25-brightgreen) ![cloc Java](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fgrug-lang%2Fgrug-for-minecraft%2Fbadges%2Fcloc-java.json) ![cloc grug](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fgrug-lang%2Fgrug-for-minecraft%2Fbadges%2Fcloc-grug.json)

[grug](https://github.com/grug-lang/grug)'s primary goal is to serve as a faithful digital preservation format for mods, so that players can continue enjoying the hard work of mod authors for decades to come.

https://github.com/user-attachments/assets/2a7949ae-643c-4274-9a06-12e528affe97

In the video above, four different Minecraft environments all hot-reload the same grug file:
* Minecraft 1.20.6 with Forge
* Minecraft Beta 1.7.3 with Ornithe
* Minecraft Beta 1.7.3 with StationAPI
* Minecraft Alpha 1.1.2_01 with Ornithe

## Licensing

If a mod contains copyrighted material or prohibits redistribution, please [open a GitHub issue](https://github.com/grug-lang/grug-for-minecraft/issues) with supporting evidence.

grug for Minecraft is not affiliated with Mojang or Microsoft. Mods may contain Minecraft assets, which are kept for archival purposes. You need your own copy of the game to run it, so please support its developers by buying it from [minecraft.net](https://www.minecraft.net).

Every mod must ship its license text as a non-empty `LICENSE` file next to its `about.json`. grug refuses to start when one is missing, so the requirement is enforced by the game itself rather than only by CI.

[`mods/examplemod`](mods/examplemod) is the reference mod that tutorials and other mods are meant to copy from. It's licensed under the [BSD Zero Clause License](https://spdx.org/licenses/0BSD.html), the license grug recommends for all mods written from scratch, so that snippets and files can be copied between mods as freely as possible.

## Long-term Plans

This repository aims to become a thoroughly vetted, centralized host for grug mods via the `mods/` directory at its root, rather than depending on external platforms like Modrinth or CurseForge. Support for downloading mods through APIs like Modrinth's may be added eventually, but isn't a priority given the `mods/` directory already covers hosting, discovery, and vetting on its own. Because `mod_api.json` restricts what mods can do, CI will be able to auto-merge pull requests that only modify grug code and come from a GitHub account listed as an author in the mod's `about.json`, while reviewers focus on resource files.

An in-game mod portal will let players browse, install, and update mods without restarting the game, get notified of new releases and changelogs, and even write new mods from scratch using a built-in text editor and Scratch-like blocks interface. Since `mod_api.json` specifies which versions of the game each function is available in (Minecraft Alpha, for example, didn't have a hunger system), the portal will also be able to disable grug files that call functions unavailable in the current version, using `e""` entity strings to detect when disabling one file cascades into disabling others that depend on it. Keeping mods centralized in this repository also means the portal can give players a way to freely copy-paste and search real-world grug code across every mod, whether to learn from it or reuse it in their own.

## For Players

Download the one jar, `grug-<version>.jar`, from the latest release on the
[Releases page](https://github.com/grug-lang/grug-for-minecraft/releases) and put it in the game's
`mods/` folder. It is the same file for every game version and mod loader. If grug does not support
your game yet, the game usually stops at launch with an error that lists the games grug runs on;
remove the jar from that game's `mods/` folder.
Minecraft 1.7.10 and 1.12.2 are supported from the release after v2.1.0.

| Game | Mod loader | Also needs |
| :--- | :--- | :--- |
| Minecraft Alpha 1.1.2_01 | Ornithe | OSL (the Ornithe Standard Libraries), installed beside it, as Ornithe's installer says |
| Minecraft Beta 1.7.3 | Ornithe | OSL |
| Minecraft Beta 1.7.3 | Babric | StationAPI |
| Minecraft 1.2.5 | Forge | nothing |
| Minecraft 1.7.10 | Forge | nothing |
| Minecraft 1.12.2 | Forge | nothing |
| Minecraft 1.20.6 | Forge | nothing |

On first launch grug creates a `grug_mods/` folder in the game directory and installs the tutorial
mod, `examplemod`, into it. The other bundled mods stay in the jar until you turn them on from the
**Grug Mods** button on the title screen, and take effect after a restart.

A recipe a mod ships may not exist on an older version of Minecraft, because an ingredient it names
is not there on that version, which leaves the recipe uncraftable there. Where that version does
have the item the recipe produces, turn on the bundled Just Enough Items mod (`mods/jei`) from the
**Grug Mods** button and click the item in its list to get one, or shift-click it for a stack, which
works with or without a creative inventory.

Windows is supported: the jar carries the native for it, and CI runs the game there, one loader on
every pull request and every loader in an installed game before a release. macOS is not supported
yet; it is tracked in
https://github.com/grug-lang/grug-for-minecraft/issues/492.

Multiplayer is supported: CI runs the whole test suite on each loader's dedicated server with a
real client joined, so the server and client split is tested on every loader.

## For Developers

### Requirements

If you are developing or building `grug-for-minecraft` from source, your system must have the following tools installed and available on your system `PATH`:

*   **Java Development Kit (JDK) 21**: Required to compile the mod loaders (specifically Forge 1.20.6 requires Java 21).
*   **Git**: Used by the Gradle script to clone and fetch the `grug-rs` repository.
*   **Rust**: Required to compile [grug-rs](https://github.com/grug-lang/grug-rs) into a static library.
*   **Python 3**: Required to execute `generate.py`, which auto-generates the C JNI bindings and Java bridge files.
*   **C Compiler**: Required to compile the generated C code and the Rust static library into the final native shared library.

### Running from Source

Use the following Gradle commands to build and run the specific mod loader environments:

| Minecraft Version | Mod Loader | Command |
| :--- | :--- | :--- |
| **1.20.6** | Forge | `./gradlew :loaders:1.20.6-forge:runClient` |
| **1.12.2** | Forge | `./gradlew -Dgrug.activeLoader=1.12.2-forge :loaders:1.12.2-forge:runClient` |
| **1.7.10** | Forge | `./gradlew :loaders:1.7.10-forge:runClient` |
| **1.2.5** | Forge | `./gradlew :loaders:1.2.5-forge:runClient` |
| **Beta 1.7.3** | Ornithe | `./gradlew :loaders:b1.7.3-ornithe:runClient` |
| **Beta 1.7.3** | StationAPI | `./gradlew :loaders:b1.7.3-stationapi:runClient` |
| **Alpha 1.1.2_01** | Ornithe | `./gradlew :loaders:a1.1.2_01-ornithe:runClient` |

### Testing

Every pull request runs the test suite in CI on the loaders and mods its diff reaches, and a red
suite blocks the merge. The commands to build and run one loader by hand, what a suite costs, the
in-game test keys and the screenshot reference rules are in [AGENTS.md](AGENTS.md).
