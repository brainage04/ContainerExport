# Development

This page covers only what differs from [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md).

`mod_side=client` in `gradle.properties` disables server GameTests. The headless GameTest run used for this mod sets `ALSOFT_DRIVERS=null` and `LIBGL_ALWAYS_SOFTWARE=1`.

## Recordings

A recorded client GameTest films `ContainerExportShowcase` (in `fabric/src/recording`) and skips the checks. A plain run does the opposite.
