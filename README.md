# Bridge Mod by AcLoTeL — Forge 1.8.9

## Build
- JDK 8 is required for this legacy ForgeGradle project.
- Gradle 2.14.1 is used by the included GitHub Actions workflow.
- Run `gradle --no-daemon clean build`.
- The distributable mod JAR is produced in `build/libs/`.

Mappings: MCP `stable_22`. Minecraft: `1.8.9`. Forge: `11.15.1.2318`.

## Controls
- Hold **B**: run the selected bridge mode.
- Press **N**: select the next mode.

This is a source project, not a precompiled or runtime-tested JAR. Client-side placement and fall-rescue behavior depend on server latency, permissions, inventory, and Minecraft's normal block-placement reach/raycast rules. Test in a private world first.
