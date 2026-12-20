# Lumina Cam — Flagship Camera × Cinema × SOOC × BYOK AI

Ứng dụng máy ảnh/quay phim Android Native phong cách **Dark Luxury AMOLED**, viết bằng **Kotlin**, **Jetpack Compose (Material 3)**, **OpenGL ES 2.0 + GLSL**, **CameraX + Camera2Interop**, **DataStore Preferences**, **ExifInterface** và **ML Kit Subject Segmentation** (có fallback quang học an toàn).

## Các giai đoạn nâng cấp đã hoàn thiện

### Giai đoạn 1 — OpenGL ES + GCam Mod China + Blackmagic Camera + 3D LUT `.cube`
- **GPU Real-time Pipeline (`CameraGLSurfaceView` + `CameraGLRenderer`):** Nối trực tiếp `SurfaceTexture` từ CameraX, chạy fragment shader **3D LUT** (`0–100%`), **Tone Curve & Lib Patcher**, **Focus Peaking** (Sobel), **Zebra Stripes** (`70%–100%`) và **Anamorphic De-squeeze** (`1.0× / 1.33× / 1.55× / 2.0×`).
- **Tách lớp hiển thị bắt buộc:** Focus Peaking, Zebra, Frame Guides và overlay AI Bố cục **chỉ hiển thị trên màn hình ngắm**, không dính vào ảnh/video lưu ra. Ảnh xuất áp dụng LUT, Tone/SOOC/HSL, Bokeh và Watermark qua `OffscreenImageRenderer` (EGL14 Pbuffer).
- **10 Config Profile JSON (Schema v2):** Lưu sẵn trong `app/src/main/assets/configs/*.json`, hỗ trợ Import/Export qua Storage Access Framework (`org.json`).
- **8 Cinema 3D LUT `.cube` (`33×33×33`):** Sinh tự động bằng script `scripts/generate_luts.py` (chỉ dùng `numpy`) với chế độ kiểm chứng `--verify` tích hợp trong GitHub Actions. Nếu chạy local chưa có file `.cube`, app tự dùng fallback LUT nội bộ an toàn.

### Giai đoạn 2 — Doka AI Framing + ReLens Bokeh/Refocus + Rack Focus + Mirrorless & SOOC
- **Doka AI Framing (4 giai đoạn) & Cuộn phim 35mm:** Nút AI gợi ý bố cục (phân tích offline rule-of-thirds / luminance hoặc online BYOK) + biểu tượng cuộn phim `FilmCanisterIcon` và dải chọn nhanh.
- **ReLens DSLR Bokeh & Refocus:** Thanh khẩu độ giả lập `f/1.4..f/16`, chọn lá khẩu (`CIRCULAR`/`OCTAGON`/`SWIRLY`), tách chủ thể bằng ML Kit Subject Segmentation (có fallback radial mask). Lưu sidecar depth mask riêng để chạm **Refocus** sau khi chụp trong Thư viện (`Lưu bản sao` hoặc `Ghi đè`).
- **Blackmagic Rack Focus `A↔B`:** Nhấn giữ để đánh dấu điểm nét `A`/`B`, chạm để kéo nét mượt `cubic ease-in-out` trong `1s / 2s / 3s`.
- **Mirocam Mirrorless & SOOC 12 Preset:** Kiểm tra hỗ trợ `RAW_SENSOR` (`RAW 14b/12b/10b` hoặc `YUV CLEAN`), tùy chọn bypass làm nét gắt (`EDGE_MODE_OFF` / `NOISE_REDUCTION_MODE_OFF`) và trình chỉnh màu **SOOC 7 tab** (`PRESETS`, `TONE`, `HSL` 8 kênh + Reset, `FX`, `DETAIL`, `CROP`, `FRAME`) kèm lưu công thức riêng.
- **Xoay 4 chiều đầy đủ & Trình phát Video / Live Photo tích hợp:** Hỗ trợ `fullSensor` (gồm cả lộn ngược đầu 180°). Thư viện nhóm ảnh theo ngày, hỗ trợ nhập ảnh qua **Android Photo Picker** (không xin quyền đọc bộ nhớ) và **phát trực tiếp video / Live Photo (`LUMINA_LIVE_*.mp4`)** ngay trong ứng dụng với Play/Pause, SeekBar, Mute/Unmute và tự lặp cho Live Photo.

### Giai đoạn 3 — Của tôi (Settings) & AI Cá Nhân BYOK
- **Màn hình `Của tôi` (`SettingsScreen`) 5 nhóm Dark Luxury:** Trợ lý AI BYOK, Ống kính & RAW, Quay phim & Blackmagic, Màu sắc & Lưu trữ (xóa cache), Thông tin ứng dụng.
- **Khách hàng AI OpenAI-compatible thuần JDK (`HttpURLConnection` + `org.json`):**
  - Không phụ thuộc plugin Gradle nặng hay SDK bên thứ ba.
  - Hỗ trợ template (`OpenAI-Compatible`, `OpenRouter`, `Gemini OpenAI Endpoint`, `Local LAN Ollama/LM Studio`, `Tùy chỉnh`).
  - Tự chuẩn hóa Base URL (`/v1`, cắt `/chat/completions` hoặc `/models` dán nhầm).
  - Lấy danh sách `/models` (ưu tiên gắn sao model có khả năng Vision).
  - **Test Vision 3 bước thực tế:** (1) Ping `/models`, (2) Chat văn bản + tự thử `max_completion_tokens`, (3) Gửi ảnh PNG `64×64` nửa trái **Đỏ** / nửa phải **Xanh** + tự kiểm tra `response_format`.
- **Bảo mật & Quyền riêng tư:**
  - API Key được mã hóa bằng **Android Keystore (`AES/GCM/NoPadding`)**, không bao giờ hiển thị lại key gốc sau khi lưu và **không ghi log API Key / header `Authorization`**.
  - Chặn **HTTP công khai** trừ khi người dùng chủ động bật cho phép; HTTP thường dùng mặc định cho IP LAN/localhost (`127.0.0.1`, `10.x`, `172.16–31.x`, `192.168.x`, `.local`).
  - Đã loại trừ file key mã hóa (`lumina_ai_secure_prefs.xml`), DataStore AI và `refocus_cache` khỏi Android Auto Backup / Device Transfer (`backup_rules.xml`, `data_extraction_rules.xml`).

## Sinh & kiểm chứng 3D LUT `.cube`

Môi trường yêu cầu: Python 3.11+ và `numpy`.

```bash
pip install --upgrade pip numpy
python3 scripts/generate_luts.py --verify
```

## Tự động build APK trên GitHub Actions

1. Đẩy mã nguồn lên nhánh `main`.
2. Mở tab **Actions** → workflow **Build Lumina Cam APK** sẽ tự cài Python 3.11 + `numpy`, chạy `python3 scripts/generate_luts.py --verify`, sau đó chạy `./gradlew :app:assembleDebug`.
3. Tải artifact **`lumina-cam-debug-apk`** về giải nén và cài `.apk`.

## Giới hạn cần kiểm thử trên thiết bị thật
- Tính năng **Camera2 Bayer RAW**, `EDGE_MODE_OFF`, `NOISE_REDUCTION_MODE_OFF` và `RAW bit depth` phụ thuộc vào phần cứng & HAL camera của từng máy Android.
- **ML Kit Subject Segmentation** cần tải mô hình Google Play services lần đầu trên máy có Play Services (nếu không sẵn có, app tự dùng mặt nạ mờ radial fallback).
- **Test Vision 3 bước & nhận xét ảnh AI** cần endpoint OpenAI-compatible thật và API Key hợp lệ từ người dùng.
- Script `scripts/generate_luts.py --verify` cần môi trường có `numpy` (đã cấu hình tự động trong GitHub Actions).

> Lưu ý: Để giữ tương thích với cấu trúc build hiện tại, `namespace` là `com.example` và `applicationId` là `com.aistudio.luminacam.xqkvrp`.
