# Jaxon Widget Gallery

[Main.java](src/app/Main.java) exercises Jaxon's lightweight AWT controls in a single 240 × 160 logical window. The desktop and web versions open at 720 × 480. All 15 targets use the same source and [manifest](jaxon.yaml).

| Tab | Try it |
| --- | --- |
| Controls | Edit Name, choose Hello or Yo, toggle uppercase and drag Copies. Enter, Done or Say It prints one to three greetings. |
| Lists | Select a message, drag the scroll thumb and sort by name or length. The selection follows the message. |
| Progress | Start a 25-step job, pause, resume, reset or open Details. |
| Dialogs | Show a message, inspect the selected list item or confirm a reset. Cancel preserves state. Reset clears the greeting output. |
| Notes | Edit multiple lines, select text across rows, scroll or try Add Line, Clear and Restore. |

Click or tap controls. Use Tab or Up and Down to move focus, Left and Right to adjust the focused control, and Space, Enter or the console action button to activate it. Left and Right switch pages when a tab has focus. From the initial Say It button, Down moves to the first tab. Escape dismisses an open choice or dialog. On dual-screen systems, use the D-pad to reach tabs above the hinge and the lower touchscreen for controls below it.

### Try the text field

On desktop and web, click **Name** or reach it with Tab or Shift+Tab. Press Ctrl+A to select the existing name, type a replacement and press Enter. Drag to select part of the name, or hold Shift while moving the caret. An empty field uses `world`. The greeting shortens long names to fit the output box.

On a controller, press Up five times from **Say It** to reach **Name**. Press the action button to open the keyboard. Move with the D-pad and press action to select a key. **Done** submits. **Close** or the cancel button keeps the edit without submitting. On touchscreens, tap the field and then the keys. On stacked screens, use the D-pad to reach a field above the hinge.

### Try the text area

Click **Notes** and place the caret in the sample. Enter inserts a line break. Shift+Arrow extends the selection, Home and End move within a row, and Page Up and Page Down move by a screen. Drag over text to select it. Scroll with the wheel or drag the thumb. Tab moves focus to **Add Line**.

On a controller, press **Down, Left, Down** from the initial **Say It** button to focus Notes. Use the D-pad to move the caret and action to open the keyboard. The preview shows the line being edited. **Enter** inserts a new line. **Done** closes the keyboard. With the keyboard closed, press cancel to reach **Add Line**. **Restore** brings back the sample. Notes are kept in memory while the gallery runs.

## Build and test

Run `jaxon build` here to build every target, or choose one with `jaxon build wasm32`, `jaxon build windows-x86` or `jaxon build 3ds`. Serve the web build with `python -m http.server 8765 --bind 127.0.0.1 --directory build/web` and open [localhost](http://127.0.0.1:8765/).

From the repository root, run `node tests/web-platform/check-gallery.mjs` after building the web target. The test checks rendered pixels and exercises keyboard and pointer interaction, including drag, sorting, pause and modal focus.

Jaxon's [Panel](../../libraries/standard-library/src/window/src/java/awt/Panel.java) routes input to buttons, grouped and independent checkboxes, a scrollbar, a list and a choice. Dialogs use an in-window modal overlay. The gallery draws the tab layout with buttons and the progress indicator with Graphics. The controls use a printable ASCII bitmap font and explicit bounds. See [windowing](../../../docs/windowing.md) for the API.

[Frame Game](../../games/frame-game/) preserves the original mountain scene and its rendering benchmark.
