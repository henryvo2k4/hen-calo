# HenCalo — AI Nutrition, Calories & Fitness Tracker (Android + Rust Core)

Ứng dụng Android theo dõi sức khỏe, dinh dưỡng, **Calories / Macro**, vận động và nhận diện bữa ăn bằng **Gemini 2.5 Flash Vision AI**, được xây dựng với kiến trúc **Kotlin (Jetpack Compose) + Rust Core (`hen-calo-core` via UniFFI)** cùng phong cách giao diện **Neumorphism (Soft UI)**.

## Kiến trúc dự án

- **`rust-core/` (`hen-calo-core`)**: Thư viện lõi viết bằng Rust, xuất bindings sang Kotlin qua **Mozilla UniFFI**:
  - `nutrition.rs`: Tính `BMR` (Mifflin-St Jeor & Katch-McArdle), `TDEE`, 4 chế độ (`Cut`, `Maintain`, `Lean Bulk`, `Body Recomp`), chia `Macro`, `Water intake`, và thuật toán `Adaptive TDEE`.
  - `activity.rs`: Lọc nhiễu tọa độ GPS, khoảng cách Haversine 3D, pace & splits từng km, tính calo chạy bộ theo công thức **ACSM** và các bộ môn tập luyện theo bảng **MET**.
  - `ai_parser.rs`: Nén & resize ảnh bữa ăn siêu nhanh (`<= 1024px`, JPEG ~120KB), dựng prompt tiếng Việt + thuật ngữ dinh dưỡng tiếng Anh, parse & sanity-check JSON từ AI (tự đối chiếu `4*P + 4*C + 9*F`).
  - `food_db.rs`: Kho thực phẩm món Việt & fitness offline + tìm kiếm fuzzy không dấu siêu nhanh.
- **`android-app/` (Kotlin + Jetpack Compose + Material 3)**:
  - **Neumorphism (Soft UI)** Design System tùy biến (`NeuCard`, `NeuButton`, `NeuCalorieRing`, `NeuMacroBar`, `NeuTextField`, `NeuBottomDock`).
  - **Offline-First** với Room SQLite + DataStore.
  - **AI Food Scanner**: CameraX + Gallery Picker -> nén ảnh bằng Rust -> Gemini 2.5 Flash Structured JSON -> màn hình tinh chỉnh khẩu phần (`0.5x` – `2.0x`) -> Lưu vào nhật ký.
  - **AI Nutrition Coach**: Gợi ý bữa ăn tiếp theo dựa trên `Calories` & `Protein` còn thiếu hôm nay.
- **`scripts/build_rust_android.sh`**: Biên dịch `.so` cho Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`) bằng `cargo-ndk` và sinh Kotlin UniFFI bindings tự động.

## Hướng dẫn mở trên Android Studio & Debug trên điện thoại thật

Repo đã **đính kèm sẵn** các thư viện Rust `.so` (`arm64-v8a`, `armeabi-v7a`, `x86_64`) và Kotlin bindings (`hen_calo_core.kt`), nên bạn **không cần cài Rust hay NDK** trên máy tính để chạy app:

1. **Clone repo về máy**:
   ```bash
   git clone https://github.com/henryvo2k4/hen-calo.git
   ```
2. **Mở bằng Android Studio**:
   - Chọn **Open** -> chọn thư mục **`hen-calo/android-app`** (không chọn thư mục gốc bên ngoài).
   - Chờ Android Studio tải dependencies & Gradle sync xong.
3. **Debug trên điện thoại Android thật**:
   - Trên điện thoại: bật **Cài đặt -> Tùy chọn nhà phát triển -> Gỡ lỗi USB (USB Debugging)**.
   - Cắm cáp USB vào máy tính và chọn thiết bị trên thanh công cụ Android Studio.
   - Bấm nút **Debug** (icon con bọ) để cài app, xem **Logcat**, và đặt breakpoint trực tiếp.
4. **Cấu hình Gemini API Key**:
   - Lấy key miễn phí tại [Google AI Studio](https://aistudio.google.com/).
   - Mở app -> tab **Settings** -> dán `Gemini API Key` và chọn `gemini-2.5-flash` -> **Lưu cấu hình Gemini**.

---

## Build từ dòng lệnh (Dành cho phát triển Rust Core)

### 1. Chạy Unit Test cho Rust Core
```bash
cd rust-core
cargo test
```

### 2. Biên dịch lại Rust Core sang Android (chỉ cần khi sửa code trong `rust-core/`)
Yêu cầu: Android NDK, `cargo-ndk`, và các Rust target (`aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`).
```bash
./scripts/build_rust_android.sh
```

### 3. Build Android APK & chạy Unit Test
```bash
cd android-app
./gradlew testDebugUnitTest assembleDebug
```
File APK sẽ được xuất tại `android-app/app/build/outputs/apk/debug/app-debug.apk`.
