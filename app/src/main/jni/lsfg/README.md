# lsfg: pictures between a video's own ones

Shows what a decoder draws with frames of LSFG (Lossless Scaling) in between, on Android 10 or newer with Vulkan 1.1.
Used by Asteria/Athena and by Lướt; the two copies are kept the same.

**Nothing of Lossless Scaling is in here.** The shaders are read on the device from the `Lossless.dll` of a copy the user
owns. Never add that file, or shaders taken from it, to a repository, a published APK or a release.

| Folder | What | From |
| --- | --- | --- |
| `core/` | reading the DLL, the LSFG 3.1 and 4 chains | [ARMSX2](https://github.com/ARMSX2/ARMSX2) `FrameGen/`, itself after Eden and [lsfg-vk](https://github.com/PancakeTAS/lsfg-vk), GPL-3.0-or-later |
| `dxbc/` | DXBC to SPIR-V, for shaders the DLL has no ready ones of | [DXVK](https://github.com/doitsujin/dxvk), zlib, see `dxbc/LICENSE.md` |
| `vma/` | Vulkan memory | [Vulkan Memory Allocator](https://github.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator), MIT |
| `shim/` | stands in for the parts of the emulator `core/` calls | here |
| `video/` | decoder → LSFG → screen, and when each picture is shown | here |
| `test/` | runs on a PC: LSFG against true pictures, `Pacer` on a make-believe screen | here |

## How a picture travels

`AImageReader` gives the decoder a surface. `VideoScreen` takes each picture as an external Vulkan image, turns it into
RGBA, lets `Interpolator` search the motion, and puts the pictures on the window with the time each is due
(`VK_GOOGLE_display_timing`). `Pacer` picks those times: whole refreshes, real pictures held back only as long as the
one before them needs, learned from the screen's reports. Without reports it reckons with the system's vsync clock
(`AChoreographer`, Android 13) and the GPU's own time.

- Generated pictures are copied into the window's images, not drawn there: some drivers fall over otherwise.
- Every picture is sent to the GPU on its own, so the first one does not wait for the second.
- When the GPU needs more than 85 % of the time there is, it rests 5 to 60 s and pictures pass through.
- GPUs without `nullDescriptor` get one empty pixel in the places LSFG leaves free, which gives the same pictures.
- The window is labelled with the data space of the video, so turning LSFG on does not change the brightness.
- HDR pictures are refused (`State.HDR`); the owner goes back to its own way.

## Tests on a PC

    cmake -S test -B out -DVULKAN_HEADERS=<folder with vulkan/vulkan.h> && cmake --build out --config Release
    out/lsfg_pacer
    out/lsfg_desktop <Lossless.dll> <cache folder> 1280 720 1 between.ppm
