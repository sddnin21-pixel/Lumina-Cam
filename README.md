# Lumina Cam — GCam Mod China × Blackmagic Cinema Edition

Ứng dụng máy ảnh chuyên nghiệp phong cách tối giản AMOLED kết hợp **GCam Mod China (AGC / LMC 8.4)** và **Blackmagic Camera**, viết bằng **Kotlin**, **Jetpack Compose (Material 3)**, **OpenGL ES 2.0 + GLSL**, **CameraX + Camera2Interop**, **DataStore Preferences** và **ExifInterface**.

## Tính năng nổi bật

### 1. Engine GPU thời gian thực (OpenGL ES 2.0 + GLSL)
- Nối trực tiếp `CameraGLSurfaceView` + `CameraGLRenderer` vào `Preview.SurfaceProvider` của CameraX qua `SurfaceTexture`.
- **GLSL Fragment Shader** thời gian thực: **3D LUT (`.cube` 1D/3D)** kèm cường độ `0–100%`, **Tone Curve & Lib Patcher** (`Contrast`, `Shadow Lift`, `Highlight Roll-off`, `Saturation`, `Sharpness`, `Vignette`, `Film Grain`), **Focus Peaking** (Sobel Xanh lá / Đỏ / Vàng), **Zebra Stripes** (`70%–100%`) và **Anamorphic De-squeeze** (`1.0× / 1.33× / 1.55× / 2.0×`).
- **Tách lớp hiển thị:** Focus Peaking, Zebra và Frame Guides **chỉ hiển thị trên màn hình ngắm**, tuyệt đối không dính vào file ảnh/video lưu ra. Ảnh chụp xuất ra được xử lý qua `OffscreenImageRenderer` (EGL14 Pbuffer) để giữ đúng màu LUT + Lib Patcher.

### 2. Phong cách GCam Mod China (AGC / LMC 8.4)
- **Dual On-Screen Sliders:** Chạm lấy nét hiện 2 thanh trượt dọc song song — bên phải chỉnh **EV / Brightness**, bên trái chỉnh **Shadows Lift** trực tiếp trên GPU; nhấn giữ khóa **AE/AF Lock**.
- **6 Config Profile + Lib Patcher:** `Leica Vibrant`, `Leica Authentic`, `Ricoh GR Positive`, `Hasselblad Natural`, `Vivo Zeiss Crisp`, `Night Sight Max`. Hỗ trợ **Import / Export file `.json`** qua Storage Access Framework (dùng `org.json` có sẵn của Android).
- **Chụp đa khung hình (HDR+ / Night Stacking):** 3 mức `ZSL` (1F), `HDR+` (3F), `HDR+E / Night` (5F) với trung bình hóa pixel & tone lift nhẹ trên Coroutine nền (giới hạn kích thước & thu hồi Bitmap để tránh OOM).
- **Nút nổi cạnh viền & tiêu cự quy đổi:** `HDR+`, `AWB`, `CFG`, `LEICA`, cùng thanh mốc ống kính theo tiêu cự quy đổi (`16mm · 23mm · 48mm · 75mm · 120mm`).
- **Leica / Xiaomi Ultra Watermark:** Tùy chọn khung **Viền trắng** hoặc **Đen nhám**, chấm đỏ tối giản, tên máy tùy chỉnh, tiêu cự, khẩu độ, tốc độ, ISO và ngày giờ EXIF.

### 3. Phong cách Blackmagic Camera (Chế độ `VIDEO`)
- **Cinema HUD Telemetry Bar:** Hiển thị chữ số `tnum` gồm `FPS` (`24/30/60`), `SHUTTER` (chạm để đổi `Shutter Angle 180°` ↔ `Shutter Speed 1/48`), `ISO`, `WB` (`Kelvin + Tint`), `LENS (mm)`, `TIMECODE` (`00:00:00:00`), `STORAGE` (dung lượng trống & phút quay ước tính).
- **Live Audio VU Meter:** Đo biên độ âm thanh thời gian thực (`-40dB` đến `0dB`, vạch Xanh / Vàng / Đỏ Peak Hold) bằng `AudioRecord`, tự dừng khi rời màn hình hoặc đang ghi hình.
- **Bảng Slate (Clapperboard):** Nhập `REEL`, `SCENE`, `TAKE` (tự tăng sau mỗi lần quay xong), `CAM`. Tự đặt tên video: `A001_S01_T01_YYYYMMDD_HHMMSS.mp4`.
- **Cinema Assist & 3D LUT `.cube`:** 5 LUT dựng sẵn (`Rec.709`, `ARRI LogC`, `Kodak 2383`, `Bleach Bypass`, `Teal & Orange`) và trình nạp tệp `.cube` tùy chỉnh qua SAF.

## Hướng dẫn nạp Config `.json` & LUT `.cube`

- **Nhập / Xuất Config JSON:** Ở chế độ `ẢNH` / `PRO`, bấm nút nổi **`CFG`** bên phải màn hình ngắm → chọn **Nhập JSON** để nạp tệp cấu hình `.json` hoặc **Xuất JSON** để lưu profile đang chỉnh (`Lib Patcher` hiện tại).
- **Cấu trúc JSON mẫu:**
  ```json
  {
    "schemaVersion": 1,
    "app": "LuminaCam",
    "id": "street_rich",
    "name": "Street Rich",
    "subtitle": "Tương phản sâu, hạt nhẹ",
    "warmTint": 0.08,
    "linkedFilterId": "classic_chrome",
    "libPatcher": {
      "contrast": 0.25,
      "shadowLift": 0.08,
      "highlightRolloff": 0.3,
      "saturation": 0.05,
      "sharpness": 0.32,
      "vignette": 0.2,
      "filmGrain": 0.14,
      "hdrFrameCount": 3
    }
  }
  ```
- **Nạp 3D LUT `.cube`:** Chuyển sang chế độ **`VIDEO`** → bấm chip **`LUT`** → chọn **Nạp `.cube`** để chọn file LUT chuẩn Adobe/DaVinci Resolve (hỗ trợ cả `LUT_1D_SIZE` và `LUT_3D_SIZE`; các LUT lớn hơn `33³` được tự động hạ mẫu về `17³` để mượt trên GPU di động).

## Cách đẩy lên GitHub và tải file APK

1. Đẩy toàn bộ mã nguồn lên nhánh `main` của repository GitHub.
2. Mở tab **Actions** → workflow **Build Lumina Cam APK** sẽ tự chạy (hoặc nhấn **Run workflow**).
3. Tải artifact **`lumina-cam-debug-apk`** về, giải nén và cài file `.apk` lên thiết bị Android.

> Lưu ý: Để giữ tương thích với cấu trúc build hiện có, `namespace` của project giữ là `com.example` và `applicationId` là `com.aistudio.luminacam.xqkvrp`. Có thể đổi `applicationId` trong `app/build.gradle.kts` trước khi phát hành riêng.
