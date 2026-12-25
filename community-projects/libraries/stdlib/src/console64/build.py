"""Prepare the AMD64 runtime and package a Jaxon console image on Windows."""
import hashlib
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path
from xml.sax.saxutils import quoteattr


action, target, folder, path, *args = sys.argv[1:]
sdk = Path(folder)
runtime = sdk / "build/jaxon"
ps4 = target == "ps4"
base = sdk.parent.parent if ps4 else sdk.parent
llvm = os.getenv("JAXON_LLVM")
bin_dir = Path(llvm) / "bin" if llvm else next(iter(sorted(base.glob("llvm-mingw-*/bin"), reverse=True)), None)
if bin_dir is None or not (bin_dir / "clang.exe").is_file():
    raise FileNotFoundError("Set JAXON_LLVM to the LLVM-MinGW installation directory")

tools = sdk / ("bin/windows" if ps4 else "bin/10.0.26100.0/x64")
triple = "x86_64-pc-freebsd12-elf" if ps4 else "x86_64-w64-windows-gnu"
clang = [bin_dir / "clang.exe", "--no-default-config", "--target=" + triple]
uwp = bin_dir / "x86_64-w64-mingw32uwp-clang++.exe"


def run(*command, cwd=None):
    subprocess.run(command, cwd=cwd, check=True)


def prepare(project):
    source = Path(__file__).resolve().parent
    awt = runtime / "awt"
    awt.mkdir(parents=True, exist_ok=True)
    backend = "ps4" if ps4 else "uwp"

    flags = ["-DJAXON_READBACK"] if os.getenv("JAXON_READBACK") == "1" else []
    if ps4:
        run(*clang, "-O2", "-fPIC", "-funwind-tables", "-isystem", sdk / "include",
            *flags, "-I", project / "native/ps4", "-c", source / "ps4.c", "-o", runtime / "runtime.o")
    else:
        run(uwp, "-std=c++20", "-O2", "-isystem", sdk / "Include/10.0.26100.0/cppwinrt",
            *flags, "-I", project / "native/uwp", "-c", source / "uwp.cpp", "-o", runtime / "runtime.o")

    for name in ("Screen.java", "GameBuffer.java", "ConsoleClock.java", "ThrowFrame.java", "build.py"):
        shutil.copyfile(source / name, runtime / name)

    shutil.copyfile(project / "sdk/awt/shared/java/platform/AwtRenderer.java", awt / "AwtRenderer.java")
    shutil.copyfile(project / "sdk/awt/console64/java/platform/DrawBackend.java", awt / "DrawBackend.java")
    print("Prepared", backend, "at", runtime)


def icon(file, size):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    rows = bytearray()
    for y in range(size):
        rows.append(0)
        for x in range(size):
            col, row = x * 10 // size, y * 10 // size
            white = row == 2 and 3 <= col <= 7 or col == 6 and 2 <= row <= 6
            white |= row == 7 and 3 <= col <= 5 or row == 6 and col == 2
            rows.extend(b"\xff\xff\xff\xff" if white else b"\x16\x44\x70\xff")

    header = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    file.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))


def appx(stage, output, version, obj, libraries):
    run(uwp, "-static", "-mwindows", "-Wl,--appcontainer", "-Wl,--stack,8388608",
        runtime / "runtime.o", obj, *libraries, "-ld2d1", "-ld3d11", "-ldxgi", "-lwindowsapp",
        "-o", stage / "Jaxon.exe")

    parts = version.split(".")
    if len(parts) > 4 or any(not part.isdecimal() or int(part) > 65535 for part in parts):
        raise ValueError("AppX requires a numeric version")

    version = ".".join(parts + ["0"] * (4 - len(parts)))
    title = quoteattr(output.stem + " (" + target + ")")
    identity = "Jaxon." + target + "." + re.sub("[^A-Za-z0-9-]", "-", output.stem)[:30]
    publisher = os.getenv("JAXON_UWP_PUBLISHER", "CN=Homebrew")
    manifest = f'''<Package xmlns="http://schemas.microsoft.com/appx/manifest/foundation/windows10"
    xmlns:uap="http://schemas.microsoft.com/appx/manifest/uap/windows10">
    <Identity Name="{identity}" Publisher={quoteattr(publisher)} Version="{version}" ProcessorArchitecture="x64"/>
    <Properties>
        <DisplayName>{title[1:-1]}</DisplayName>
        <PublisherDisplayName>Jaxon</PublisherDisplayName>
        <Logo>Store.png</Logo>
    </Properties>
    <Dependencies>
        <TargetDeviceFamily Name="Windows.Universal" MinVersion="10.0.19041.0" MaxVersionTested="10.0.26100.0"/>
    </Dependencies>
    <Resources><Resource Language="en-us"/></Resources>
    <Applications>
        <Application Id="App" Executable="Jaxon.exe" EntryPoint="Jaxon.App">
            <uap:VisualElements DisplayName={title} Description={title} BackgroundColor="#164470"
                Square150x150Logo="Tile.png" Square44x44Logo="Icon.png"/>
        </Application>
    </Applications>
</Package>'''
    (stage / "AppxManifest.xml").write_text(manifest, encoding="utf-8")
    for name, size in (("Tile", 150), ("Icon", 44), ("Store", 50)):
        icon(stage / (name + ".png"), size)

    package_file = stage.parent / "signed.appx"
    run(tools / "makeappx.exe", "pack", "/d", stage, "/p", package_file, "/o")
    thumbprint = os.getenv("JAXON_UWP_CERT")
    signer = ["/sha1", thumbprint] if thumbprint else ["/n", publisher.removeprefix("CN=")]
    run(tools / "signtool.exe", "sign", "/fd", "SHA256", *signer, package_file)
    shutil.copyfile(package_file, output)


def package(stage, output, version, obj, libraries):
    os.environ["OO_PS4_TOOLCHAIN"] = str(sdk)
    elf = Path(str(output) + ".elf")
    run(bin_dir / "ld.lld.exe", "-m", "elf_x86_64", "-pie", "--script", sdk / "link.x",
        "--eh-frame-hdr", "-L", sdk / "lib", sdk / "lib/crt1.o", runtime / "runtime.o", obj,
        *libraries, "-lc", "-lkernel", "-lSceVideoOut", "-lScePad", "-lSceUserService", "-o", elf)
    run(tools / "create-fself.exe", "-in", elf, "-out", stage / "app.oelf",
        "--eboot", stage / "eboot.bin", "--paid", "0x3800000000000011")

    sample = sdk / "samples/hello_world"
    (stage / "sce_sys/about").mkdir(parents=True)
    (stage / "sce_module").mkdir()
    files = ["eboot.bin", "sce_sys/icon0.png", "sce_sys/param.sfo"]
    for name in ("sce_sys/about/right.sprx", "sce_module/libc.prx", "sce_module/libSceFios2.prx"):
        shutil.copyfile(sample / name, stage / name)
        files.append(name)

    icon(stage / "sce_sys/icon0.png", 512)
    digest = hashlib.sha256(output.stem.encode()).hexdigest()
    title = "JAXN%05d" % (int(digest[:8], 16) % 100000)
    content = "IV0000-" + title + "_00-" + digest[:16].upper()
    parts = version.split(".")
    release = "%02d.%02d" % (int(parts[0]), int(parts[1]) if len(parts) > 1 else 0)
    os.environ.setdefault("DOTNET_ROOT", str(sdk.parent / "dotnet"))
    os.environ["DOTNET_ROLL_FORWARD"] = "Major"
    pkg = tools / "PkgTool.Core.exe"
    sfo = "sce_sys/param.sfo"
    run(pkg, "sfo_new", sfo, cwd=stage)

    for key, length, value in (("APP_TYPE", 4, 1), ("APP_VER", 8, release), ("ATTRIBUTE", 4, 0),
                               ("CATEGORY", 4, "gd"), ("CONTENT_ID", 48, content), ("DOWNLOAD_DATA_SIZE", 4, 0),
                               ("SYSTEM_VER", 4, 0), ("TITLE", 128, output.stem), ("TITLE_ID", 12, title),
                               ("VERSION", 8, release)):
        kind = "Integer" if isinstance(value, int) else "Utf8"
        run(pkg, "sfo_setentry", sfo, key, "--type", kind, "--maxsize", str(length), "--value", str(value), cwd=stage)

    run(tools / "create-gp4.exe", "-out", "pkg.gp4", "--content-id=" + content, "--files", " ".join(files), cwd=stage)
    run(pkg, "pkg_build", "pkg.gp4", ".", cwd=stage)
    shutil.copyfile(stage / (content + ".pkg"), output)
    shutil.copyfile(stage / "eboot.bin", str(output) + ".eboot.bin")


if action == "prepare":
    prepare(Path(path))
elif action == "link":
    version, obj, *libraries = args
    output = Path(path).absolute()

    with tempfile.TemporaryDirectory(dir=runtime) as folder:
        # Clang reopens the image for each .incbin. Keep those reads off shared drives.
        shutil.copyfile(path + ".bin", Path(folder) / (output.name + ".bin"))
        run(*clang, "-c", str(output) + ".s", "-o", Path(obj).absolute(), cwd=folder)

        stage = Path(folder) / "app"
        stage.mkdir()
        build = package if ps4 else appx
        build(stage, output, version, obj, libraries)
else:
    raise ValueError(action)
