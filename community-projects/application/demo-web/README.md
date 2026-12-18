# Browser demo

Run `jaxon build` here and open `build/web/index.html` directly in a browser. The page embeds the compiled WebAssembly module and JavaScript. The browser console prints `Hello from Jaxon!` when Java starts.

Move the slider to change the target frame rate. At 60 FPS the budget is 16.67 milliseconds per frame. At 120 FPS it drops to 8.33 milliseconds.

[jaxon.yaml](jaxon.yaml) pins the WebAssembly SDK to `1.1.4` and selects a [custom HTML template](web/index.html). The [startup function](js/start.js) connects the slider to the Java `frameTime` export in [Main.java](src/app/Main.java).
