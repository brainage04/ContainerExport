# Development

Initialized from ModernMinecraftModTemplate with `./init.sh --side=client ContainerExport`, using the `io.github.brainage04.multiloader-mod-conventions` plugin from FabricModdingConventions **2.4.20**. `mod_side=client` disables server GameTests.

```shell
heavy status
heavy --quick --label containerexport-build -- ./gradlew --no-daemon build
heavy --label containerexport-gametests -- env ALSOFT_DRIVERS=null LIBGL_ALWAYS_SOFTWARE=1 ./gradlew --no-daemon -Pfabricmoddingconventions.devClientOptions=/nonexistent runAllGameTests
```

The convention's production client runner uses Xvfb. Headless runs need Xvfb and Mesa/OpenGL/windowing libraries, as documented by ModernMinecraftModTemplate. Recording is optional (`:fabric:recordClientGameTest`) and additionally requires ffmpeg and PipeWire tools.

Build artifacts are collected under `build/libs/`: `containerexport-1.0.0.jar` (Fabric) and `containerexport-neoforge-1.0.0.jar` (NeoForge).
