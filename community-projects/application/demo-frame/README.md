# Frame demo

The same Java program displays an animated sunset on Windows x86 and in a browser. Move the pointer to position the sun. Press Space to pause or resume the water.

Run `jaxon build` here to build both targets.

| Target | Build command | Run |
| --- | --- | --- |
| Windows x86 | `jaxon build windows-x86` | Open `build/windows/demo.exe`. |
| WebAssembly | `jaxon build wasm32` | Serve `build/web` over HTTP and open `index.html`. |

[Main.java](src/app/Main.java) creates a `Frame` with one `Canvas`. Each call to `paint` updates the same `BufferedImage`. Jaxon's `Canvas.present` scales the image to the window.
