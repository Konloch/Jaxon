# demo-game — Jaxon Breakout

To play in a browser, run these commands from this directory and open [localhost](http://127.0.0.1:8765/).

```sh
jaxon build wasm32
python -m http.server 8765 --bind 127.0.0.1 --directory build/web
```

This copy of [demo-frame](../demo-frame) compares incremental drawing across desktop, browser and console builds. Its [manifest](jaxon.yaml) pins all 15 targets to SDK version `1.1.4`. Each compiles the same `src` directory and starts at `app.Main`. Clear all 108 bricks with three lives.

The top display shows your score, player number and remaining lives. Blue bricks score one point each, increasing by one per row up to six for red. The ball speeds up every 20 bricks. Hit it near the paddle edge for a wider angle.

Use a command below to build one target, or run `jaxon build` here once all the [external toolchains](../../../docs/porting-to-new-target.md#1-establish-the-sdk-requirements) are installed. Linux requires an X11 display and the 32-bit ELF loader, `libdl.so.2` and `libX11.so.6`.

| Target | Build command | Run |
| --- | --- | --- |
| Windows x86 | `jaxon build windows-x86` | Open `build/windows/Breakout.exe`. |
| Linux x86 | `jaxon build linux-x86` | Run `./build/linux/Breakout`. |
| WebAssembly | `jaxon build wasm32` | Serve `build/web` over HTTP and open `index.html`. |
| Game Boy Advance | `jaxon build gba` | Open `build/gba/Breakout.gba` in mGBA. |
| Nintendo DS | `jaxon build nds` | Open `build/nds/Breakout.nds` in [melonDS](../../../docs/nds.md). |
| Nintendo Switch | `jaxon build switch` | Open [`build/switch/Breakout.nro`](../../../docs/switch.md) in a homebrew-capable emulator. |
| Nintendo 3DS | `jaxon build 3ds` | Load `build/3ds/Breakout.3dsx` in a 3DS emulator. |
| PlayStation Vita | `jaxon build vita` | Install `build/vita/Breakout.vpk` in Vita3K. |
| PlayStation Portable | `jaxon build psp` | Open `build/psp/EBOOT.PBP` in PPSSPP. |
| PlayStation | `jaxon build ps1` | Load `build/ps1/Breakout.exe` as a PS-X EXE in PCSX ReARMed. |
| PlayStation 2 | `jaxon build ps2` | Use Play! to load `build/ps2/Breakout.elf`. |
| Nintendo 64 | `jaxon build n64` | Open `build/n64/Breakout.z64` in RMG. |
| GameCube | `jaxon build gamecube` | Open `build/gamecube/Breakout.dol` in Dolphin. |
| Wii | `jaxon build wii` | Open `build/wii/Breakout.dol` in Dolphin. |
| Wii U | `jaxon build wiiu` | Open `build/wiiu/Breakout.rpx` in Cemu. |

Click or tap to serve or play again. During play, move the mouse or drag to steer. Lift and reposition the stylus as often as you like. Only a key or controller button can pause or resume the game.

On Wii U, move with the GamePad D-pad or left stick, press A or Plus to serve or pause, and press Minus to exit.

On 3DS, a single 320 × 480 playfield spans both screens. The score and bricks appear in the centered 320 × 240 area on the top screen. The paddle appears on the lower touchscreen. Move with the D-pad, Circle Pad or a drag. Press A to serve or pause. Start exits.

On PS1 and PS2, move with the D-pad, press Cross or Start to serve or pause, and press Select to close. See the [console guide](../../../docs/consoles.md) for SDK setup and emulator checks.

On Switch, move with the D-pad or stick. Press A to serve, pause or resume. Drag to steer and press Plus to exit.

On Windows, Linux and in the browser, move with the mouse or the left and right arrow keys. Press Space to serve or play again. Press Escape or Space to pause and resume.

On GBA and NDS, use the D-pad to move and A or Start to serve, pause, resume or play again. On NDS, tap the lower screen to serve and drag to steer. In melonDS, release and click again to reposition the paddle.

The [shared Java game](src/app) uses [java.platform.GameCanvas](../../../docs/porting-to-new-target.md#3-implement-the-platform-api) for timing, input and drawing. Each platform supplies its own implementation. GBA scales the logical canvas to 240 × 160. NDS stretches the same canvas across both screens at 256 × 384. The bricks are on the top screen and the paddle is on the bottom. When [adding a target](../../../docs/porting-to-new-target.md), keep the entry point and game sources shared.
