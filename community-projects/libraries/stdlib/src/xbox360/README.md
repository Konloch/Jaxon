# Xbox 360

Jaxon emits a big-endian PowerPC object, links it with devkitPPC and packages the ELF with xsdk. The runtime targets Xenia Canary. It uses a single Java thread, a 64 MiB heap and controller 1. The display defaults to 640×480 for AWT. Jaxon3D reads the system widescreen flag and calls `xboxSetDisplay` with 640×480 or 1280×720 before allocating the framebuffers.

## Setup

Install devkitPro with devkitPPC and put Python 3 on PATH for xsdk (`python.exe` on Windows, `python3` elsewhere). Check out Jaxon3D next to Jaxon and [xsdk](https://github.com/xenosworks/xsdk) next to devkitPro. The tested versions are devkitPPC GCC 16.2.0 and xsdk commit `9e6de98`. Set `XSDK` to the absolute xsdk directory if it lives elsewhere.

Run from the Jaxon repository. Repeat `jaxon toolchain prepare xbox360 ../Jaxon3D` after changing xsdk, the platform runtime or Jaxon3D's Xbox 360 renderer.

```powershell
jaxon toolchain set devkitpro E:\emu-devkit\devkitPro
jaxon toolchain prepare xbox360 ../Jaxon3D
jaxon toolchain check xbox360
jaxon new MyGame xbox360
Set-Location MyGame
jaxon build xbox360
E:\emu\Xenia\xenia_canary.exe --async_shader_compilation=false build\xbox360\mygame.xex
```

The setup builds a subset of xsdk into `build/jaxon/libjaxon.a` under xsdk. Project libraries use devkitPPC's calling convention. The swap adapter handles the two stack arguments of the kernel's VdSwap function. Additional kernel imports may require their own calling convention adapters. See xsdk's LICENSE and THIRD_PARTY_NOTICES.md when distributing titles.

## Drawing and controls

Jaxon3D batches AWT rectangles as Xenos triangles. Pixel buffers upload as textures. Unsupported drawing operations replay in software. Set `JAXON_SOFTWARE=1` during compilation to select the software AWT renderer. Presentation still uses Xenos.

For hardware 3D, run `python -B native/xbox360/prepare.py` from the Jaxon3D root before `jaxon build xbox360`. The robot uses the shared Java demo with the Xenos mesh library.

The D-pad and left stick send arrow keys. A or Start sends Space, B sends Escape and Back closes the frame. Debug output goes to Xenia's log.

## Frame check

Append `--readback` to the setup command, then run the following from Jaxon with a working Vulkan driver. The test samples the GPU output before and after switching to software drawing. Run setup again without the flag for normal builds.

```powershell
python -B ../Jaxon3D/tests/awt-console/check.py xbox360 E:\emu\Xenia\xenia_canary.exe
```
