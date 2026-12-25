# stdlib

`stdlib` is Jaxon's full standard library. The [firmware runtime](../stdlib-micro/) lives in a separate directory.

Jaxon desktop applications compile against the shared Java runtime in `src/shared/src` and the platform code in `src/windows`, `src/linux`, or `src/macos`.

## Desktop Vulkan

Jaxon embeds [VulkanCanvas](src/vulkan/shared/java/platform/VulkanCanvas.java) and [java.vulkan](src/vulkan/shared/java/vulkan) for Windows, Linux and macOS on AMD64 and ARM64. Import them directly in desktop projects with SDK 1.1.4 or later. Linux projects list `libX11.so.6` under the target's `native` entries to select the dynamic desktop profile. Cross-compilation needs no target Vulkan libraries. At runtime Jaxon looks for `vulkan-1.dll`, `libvulkan.so.1` or `libvulkan.1.dylib` and a compatible driver.

Extend `java.platform.VulkanCanvas` and call `runWindow(title, width, height, words, vertex, fragment)`. Supply the storage capacity in 32-bit words and compiled SPIR-V arrays. Jaxon owns the window, surface, queue, swapchain and presentation.

* Advance state in `updateFrame()`.
* In `renderVulkan(renderer)`, call `renderer.begin(clearColor, getWidth(), getHeight())` and skip drawing if it returns false. Write `renderer.data` for shader set 0, binding 0. Call `renderer.draw(vertexCount, firstInstance)` for each batch and `renderer.finish(usedWords)` once.
* Implement `renderSoftware(int[] pixels)` for the same frame in ARGB. Jaxon switches to this callback if Vulkan setup or presentation fails. A frame can reach both callbacks, so avoid advancing state inside them.

For offscreen processing use [VulkanRenderer](src/vulkan/shared/java/vulkan/VulkanRenderer.java) with an output array and `begin(clearColor)`. This path requires Vulkan. The lower-level `VK` bindings and `VulkanDevice` can also be used independently.

To update the generated entry points, run `python src/vulkan/generate.py path/to/vk.xml` with the Vulkan-Headers v1.3.300 registry. After changing runtime sources, regenerate the embedded bundle from the Jaxon repository root with `node tests/web-platform/bundle.mjs` and rebuild Jaxon.

# Notes
+ Originally based off [work by @Stefan Frenz](https://fam-frenz.de/stefan/native.html)
