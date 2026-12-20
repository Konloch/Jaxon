# Jaxon Frame Game

This is the original landscape benchmark. The [widget gallery](../../application/demo-gui/) exercises the shared AWT controls.

Change a mountain scene using a switch, a slider and a reset button. [Main.java](src/app/Main.java) creates one `java.awt.Frame`, adds a `Canvas` and registers keyboard, mouse and focus listeners. [Panel.java](src/app/Panel.java) draws the controls, lettering and preview with `Graphics.fillRect`. The controls are part of this example. Jaxon's AWT subset does not supply native widgets.

| Action | Mouse or touchscreen | Keyboard or gamepad |
| --- | --- | --- |
| Select a control | Click or tap its row | Up or Down |
| Toggle night mode | Press Night Mode | Space, Enter or the console action button |
| Move the sun or moon | Drag the Orbit slider | Left or Right, or activate the slider to advance one step |
| Restore daylight and the starting position | Press Reset Scene | Select Reset Scene and activate it |

The highlighted row has focus. On DS and 3DS, the preview occupies the upper display and the controls occupy the lower touchscreen.

## Build

Every target in [jaxon.yaml](jaxon.yaml) uses the same `src` tree. Run `jaxon build` here to build all 15 targets or select one.

```sh
jaxon build wasm32
python -m http.server 8765 --bind 127.0.0.1 --directory build/web
```

Open [localhost](http://127.0.0.1:8765/) for the browser version. Use `jaxon build windows-x86` for `build/windows/FrameGame.exe` or `jaxon build linux-x86` for `build/linux/FrameGame`. For example, `jaxon build nds` creates `build/nds/FrameGame.nds`. See the [console toolchain guide](../../../docs/consoles.md) for SDK setup.

For the two Breakout implementations, see [Breakout](../breakout) and [AWT Breakout](../breakout-awt).
