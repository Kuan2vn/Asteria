<p align="center"><img src="docs/asteria.png" width="112" alt="Asteria"> <img src="docs/athena.png" width="112" alt="Athena"></p>

# Asteria / Athena

An Android client for streaming your PC with [Apollo](https://github.com/ClassicOldSong/Apollo), Vibepollo or
[Sunshine](https://github.com/LizardByte/Sunshine). It is a fork of
[Artemis](https://github.com/ClassicOldSong/moonlight-android), which is a fork of
[Moonlight](https://github.com/moonlight-stream/moonlight-android), tuned for the OnePlus Pad Pro and the OnePlus 15.

**Asteria and Athena are the same app.** Only the name and the logo differ, so take the one you like. They share one
application id: installing one replaces the other and keeps your PCs and settings.

![Quick menu over a stream](docs/menu.png)

<p><img src="docs/settings-glass.png" width="270" alt="Settings, liquid glass"> <img src="docs/settings-clay.png" width="270" alt="Settings, clay"></p>

## What is different from Artemis

- **Look**: 65 colour schemes, 16 of them with a drawn backdrop, and six kinds of blocks: liquid glass, solid, clay,
  comic, outline and flat. Dark and light, for every page and for the menu in the stream.
- **Quick menu**: press Back or tap the picture with three fingers. Hold an entry for its own settings, or to move it
  between the front and "Other settings". Aspect ratio, resolution, frame rate and bitrate can be changed while
  streaming, the stream reconnects by itself.
- **Leaving the stream**: go to another app, turn the screen off or tuck the floating window away, and the stream waits
  for 5 minutes (off, 1, 5, 15 or 30). Coming back shows the picture at once instead of connecting again. "Pause" in the
  quick menu does the same on purpose, "Quit Session" also closes the app on the PC.
- **Settings**: what is changed often comes first, the rest is under "Advanced", and related settings link to each
  other. Hold a setting to pin it to the first page. Search works without accents.
- **On-screen gamepad**: 25 ready layouts on one page, sorted by kind or by the name of a game: shooters, Souls style,
  attack with X and Y, magic, open world, turn-based, racing, fighting games and more. The layout that fits the game you
  stream is offered first. One place can do several things: tap, hold, pull to aim or to press one of four other
  buttons, push the stick beyond its rim to run. All of it can be changed for each button, with combinations, turbo and
  macros. Every button can be moved, resized, made see-through or given another shape. Twelve themes.
- **Small, medium or large buttons**: one tap in the quick menu. Buttons grow and shrink around your thumbs, so they stay
  within reach, and stop where they would lie on each other. The room between them has a slider of its own.
- **Swap buttons**: changed the controls in the game, say dodge from A to B? Keep the ready layout and trade the two
  buttons in one step: "Swap buttons" in the quick menu lists what each button does. Everything stays where it was.
- **Move a whole group**: in the editor, drag one button and those around it come along. Tap a button to add it to the
  group or leave it out, pull the corner to resize them all.
- **Drag areas**: draw an area anywhere, for example above X Y A B, and drag in it to move the right or left stick. Or put
  a small R at the left edge, to aim with the left hand while the right hand fires. One ready shooter layout does both.
- **Swipe to aim**: games with a gamepad want the right stick, phones are made for swiping. "Turning the camera" in the quick
  menu changes a layout from dragging to swiping as in mobile games and back: the camera turns as far as your finger goes,
  with the dead zone of the game made up for. The finger on the trigger can aim the same way.
- **Explained**: the "i" on each layout lists what every button does, with its meaning in the game. "How to combine" in
  the editor has ten examples of buttons that do several things, ready to use.
- **Fits hands and screen**: buttons have their real size in millimetres on a phone, a tablet or a foldable. Rest both
  thumbs on the screen for a second and all layouts move there. They keep clear of the camera hole, and a pull from the
  edge does not go back. If a device reports a wrong screen size, a bank card sets it right.
- **Keyboard and touchpad**: a floating keyboard, shortcut buttons, and a floating touchpad with the gestures of a
  Windows precision touchpad. The keyboard comes in ten arrangements,
  shown side by side with pictures, key sizes and what each is good for: 60% with room between the letters and Ctrl, Win,
  Shift and Enter, standard 60%, commands in columns at the sides, large letters, 75% with F row, two halves, Alice, and
  smaller ones for the hands. Esc, `, Ctrl, Win, Alt and the arrows are always there, and ?123 turns the page to every
  sign, F1 to F12, Home, End and more. Pull a key down for its sign; commands brushed while typing are ignored; the keys
  adapt to where your fingers land. The space bar starts below X, for the left thumb.
  The two split keyboards have no window behind the keys and draw back to the edges when made smaller; the two-thumb one
  has a pad of commands that can be dragged about, or out to the edge to hide it.
- **Monitors**: switch to another monitor of the PC from the quick menu or the ?123 page (Sunshine, Apollo, Vibepollo).
- **Extra frames**: shows a 60 FPS stream as 120, made on the tablet or phone by the frame generation of
  [Lossless Scaling](https://store.steampowered.com/app/993090/Lossless_Scaling/), so the stream needs no more bandwidth.
  Off until you turn it on, and you bring your own copy: pick its `Lossless.dll` in the settings. Nothing of it is in
  this app. LSFG 3.1, LSFG 4 (from Lossless Scaling 3.3), or by itself: LSFG 4 while the GPU has time to spare. Each frame is shown a little later, because the one after it has to arrive first. Android 10, Vulkan and an
  Adreno 7xx or newer (or a GPU as fast); not for HDR.
- **Picture**: sizes in the ratio of your screen, a pinned refresh rate, no stretching in floating windows.

Interface texts of the new parts are in English and Vietnamese.

## Install

Take an APK from [Releases](https://github.com/Kuan2vn/Asteria/releases). They are for 64-bit ARM devices (arm64-v8a).
Pair as with Moonlight: open the app, tap your PC and enter the PIN in the web page of Apollo or Sunshine.

## Build

Android SDK 36, NDK 27.0.12077973 and JDK 17 are needed.

```
git clone --recursive https://github.com/Kuan2vn/Asteria.git
cd Asteria
./gradlew assembleNonRoot_gameRelease -Pabis=arm64-v8a                  # Asteria
./gradlew assembleNonRoot_gameRelease -Pabis=arm64-v8a -Pbrand=athena   # Athena
```

## Credits and license

Streaming itself is the work of the [Moonlight](https://github.com/moonlight-stream) team and of
[ClassicOldSong](https://github.com/ClassicOldSong), who made Artemis and Apollo. This is an independent build, please
don't report its problems to them. The ready gamepad layouts follow ideas that players share for
[Better xCloud](https://github.com/redphx/better-xcloud). The extra frames run on the LSFG code of
[ARMSX2](https://github.com/ARMSX2/ARMSX2), Eden and [lsfg-vk](https://github.com/PancakeTAS/lsfg-vk), see
[app/src/main/jni/lsfg](app/src/main/jni/lsfg/README.md). Changes in this fork by [Kuan2vn](https://github.com/Kuan2vn).

[GNU General Public License v3.0](LICENSE.txt), like the projects it comes from.

---

## Tiếng Việt

Asteria và Athena là **cùng một app**, chỉ khác tên và logo. Đây là bản Artemis/Moonlight làm lại giao diện và chỉnh
riêng cho OnePlus Pad Pro và OnePlus 15. Tải APK ở [Releases](https://github.com/Kuan2vn/Asteria/releases). Hai bản dùng
chung mã ứng dụng, nên cài bản này sẽ thay bản kia và giữ nguyên PC đã ghép cùng cài đặt.

- Bấm Back hoặc chạm 3 ngón để mở menu nhanh, giữ một ô để chỉnh hoặc chuyển chỗ.
- Giữ một mục trong Cài đặt để ghim ra trang đầu hoặc cất vào Nâng cao.
- Thoát ra hoặc ẩn cửa sổ nổi thì luồng stream vẫn chờ 5 phút (chỉnh được), quay lại là có hình ngay. Nút
  "Tạm dừng" trong menu nhanh cũng vậy, còn "Thoát phiên" thì đóng cả ứng dụng trên PC.
- Chèn khung (LSFG): Cài đặt > Độ trễ, codec và HDR > Chèn khung hình, chạm "Lossless.dll" và chọn tệp này trong bản
  Lossless Scaling của bạn trên PC (`Steam\steamapps\common\Lossless Scaling`). Sau đó bật tắt bằng ô "Chèn khung" trong
  menu nhanh, giữ ô để chọn x2, x3, x4 và mô hình 3.1, LSFG 4 (từ Lossless Scaling 3.3) hoặc Tự động. Stream 60 FPS hiện thành 120, không tốn thêm băng thông, đổi lại hình lên trễ
  hơn một chút. Chưa dùng được với HDR.
- Bàn phím có 5 kiểu (Chuẩn PC, Đầy đủ, Alice, Hai ngón cái, Gọn), mỗi kiểu 5 cỡ, chọn trong menu ba chấm của bàn phím.
  Màn ngang và màn dọc nhớ kiểu riêng. Space bắt đầu ngay dưới phím X cho người gõ bằng ngón cái trái; bên phải Space là
  các phím tắt, giữ một phím để đổi.
- Kéo biểu tượng góc ở thanh trên bàn phím để đổi cỡ. Chạm biểu tượng đó để khóa tỉ lệ, chạm lần nữa để kéo tự do.
- Chạm ?123 để lật sang mọi ký hiệu, F1–F12, Home, End. Vuốt từ ?123 sang một phím rồi thả ra là tự về trang chữ. Muốn
  hàng F luôn hiện thì bật trong menu ba chấm.
- Tay cầm ảo có 25 bố cục sẵn, xếp theo loại hoặc theo tên game. Khi tay cầm đang hiện, menu nhanh có hàng Sửa nút,
  Bố cục, Kiểu dáng. Vào Bố cục là thấy gợi ý hợp với game đang chơi và nút "Tất cả bố cục sẵn".
- Một nút làm được nhiều việc: Sửa nút, chạm vào nút, phần "Một nút, nhiều việc" (chạm, giữ, kéo, đẩy quá mép).
  "Cách gán và mẫu" có 10 ví dụ lấy dùng ngay.
- Cỡ nút: bấm "Cỡ nút" trong menu nhanh, chọn Nhỏ, Vừa, To hoặc kéo thanh. Nút to nhỏ quanh ngón cái nên không lệch tầm
  tay, khoảng cách giữa các nút chỉnh riêng được.
- Vuốt để ngắm như game mobile: bấm "Xoay camera" trong menu nhanh, chọn "Vuốt như mobile". Mọi vùng kéo R của bố
  cục đổi thành vùng vuốt, bấm lại là về như cũ. Trong game đặt độ nhạy camera cao nhất, rồi chỉnh "Vùng chết của game".
- Đổi nút: bạn đã đổi nút trong game, ví dụ né từ A sang B? Bấm "Đổi nút" trong menu nhanh, chọn hai mũi tên ở hàng của
  nút né rồi chọn B. Bố cục giữ nguyên, chỉ hai nút đổi cho nhau.
- Dời cả cụm: Sửa nút, chọn Kéo "Cả cụm", kéo một nút là cả cụm đi theo. Chạm để thêm hoặc bỏ nút khỏi cụm.
- Vùng kéo: Sửa nút, "Vùng kéo R, L", tự vẽ một vùng hoặc lấy chỗ có sẵn (như phía trên X Y A B), hoặc đặt nút R nhỏ ở
  mép trái để tay trái ngắm, tay phải bắn.
- Nút "i" ở mỗi bố cục giải thích từng nút làm gì, kèm ý nghĩa trong game.
