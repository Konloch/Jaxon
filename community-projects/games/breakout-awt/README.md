# Jaxon AWT Breakout

Clear all 108 bricks with three lives. Move the paddle with the mouse or the left and right arrow keys. Press Space or click to serve, pause, resume or play again. Losing focus pauses the game.

The top display shows your score, player number and remaining lives. Blue bricks score one point each, increasing by one per row up to six for red. The ball speeds up every 20 bricks. Hit it near the paddle edge for a wider angle.

The [manifest](jaxon.yaml) pins all 15 targets to SDK version `1.1.4`. Each builds `app.Main` from the same `src` directory. Use a command below to build one target, or run `jaxon build` here once all the [external toolchains](../../../docs/porting-to-new-target.md#1-establish-the-sdk-requirements) are installed. Linux requires an X11 display and the 32-bit ELF loader, `libdl.so.2` and `libX11.so.6`.

| Target | Build command | Run |
| --- | --- | --- |
| Windows x86 | `jaxon build windows-x86` | Open `build/windows/BreakoutAWT.exe`. |
| Linux x86 | `jaxon build linux-x86` | Run `./build/linux/BreakoutAWT`. |
| WebAssembly | `jaxon build wasm32` | Serve `build/web` over HTTP and open `index.html`. |
| Game Boy Advance | `jaxon build gba` | Open `build/gba/BreakoutAWT.gba` in mGBA. |
| Nintendo DS | `jaxon build nds` | Open `build/nds/BreakoutAWT.nds` in melonDS. |
| Nintendo Switch | `jaxon build switch` | Open [`build/switch/BreakoutAWT.nro`](../../../docs/switch.md) in a homebrew-capable emulator. |
| Nintendo 3DS | `jaxon build 3ds` | Load `build/3ds/BreakoutAWT.3dsx` in a 3DS emulator. |
| PlayStation Vita | `jaxon build vita` | Install `build/vita/BreakoutAWT.vpk` in Vita3K. |
| PlayStation Portable | `jaxon build psp` | Open `build/psp/EBOOT.PBP` in PPSSPP. |
| PlayStation | `jaxon build ps1` | Load `build/ps1/BreakoutAWT.exe` as a PS-X EXE in PCSX ReARMed. |
| PlayStation 2 | `jaxon build ps2` | Use Play! to load `build/ps2/BreakoutAWT.elf`. |
| Nintendo 64 | `jaxon build n64` | Open `build/n64/BreakoutAWT.z64` in RMG. |
| GameCube | `jaxon build gamecube` | Open `build/gamecube/BreakoutAWT.dol` in Dolphin. |
| Wii | `jaxon build wii` | Open `build/wii/BreakoutAWT.dol` in Dolphin. |
| Wii U | `jaxon build wiiu` | Open `build/wiiu/BreakoutAWT.rpx` in Cemu. |

On Wii U, move with the GamePad D-pad or left stick, press A or Plus to serve or pause, and press Minus to exit. Tap to serve and drag to steer.

On 3DS, a single 320 × 480 playfield spans both screens. The score and bricks appear in the centered 320 × 240 area on the top screen. The paddle appears on the lower touchscreen. Move with the D-pad, Circle Pad or a drag. Press A or tap to serve or pause. Start exits.

On PS1 and PS2, move with the D-pad, press Cross or Start to serve or pause, and press Select to close. See the [console guide](../../../docs/consoles.md) for SDK setup and emulator checks.

[Main.java](src/app/Main.java) handles input and runs [Game.java](src/app/Game.java) at 60 steps per second. Each call to `paint` redraws a 640 × 480 `BufferedImage` (240 × 160 on GBA). Jaxon's `Canvas.present` scales the image to the display. Use the D-pad and A or Start on GBA and DS. On Switch, move with the D-pad or stick, press A to serve or pause and press Plus to exit. The [optimized variant](../breakout) redraws only changed areas.
