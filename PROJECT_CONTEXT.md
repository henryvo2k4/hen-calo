# PROJECT_CONTEXT.md — Ngữ cảnh & Yêu cầu toàn dự án HenCalo

Tài liệu này cung cấp đầy đủ ngữ cảnh, ý tưởng, kiến trúc kỹ thuật, quy chuẩn giao diện và lộ trình phát triển của dự án **HenCalo** để AI Agent (trong Android Studio / IDE) nắm bắt chính xác khi tiếp tục phát triển hoặc debug.

---

## 1. Mục tiêu & Ý tưởng sản phẩm
**HenCalo** là ứng dụng Android theo dõi sức khỏe, dinh dưỡng, **Calories / Macro** và vận động tích hợp AI, hướng tới 3 tiêu chí cốt lõi:
1. **Chạy được thực tế**: Kiến trúc thực dụng, build APK ổn định, chạy mượt trên thiết bị Android thật (`minSdk = 26`, `targetSdk = 35`).
2. **Đúng về mặt khoa học**: Các công thức sinh lý (`BMR`, `TDEE`, `Macro`, `MET`, `ACSM`, `Adaptive TDEE`) được cài đặt và unit-test chặt chẽ trong Rust Core; kết quả AI luôn đi qua bước sanity-check và cho phép người dùng tinh chỉnh khẩu phần (Human-in-the-loop) trước khi lưu.
3. **Nhẹ & tiết kiệm pin (Offline-First)**: APK gọn nhẹ (~15–20MB bản release), không nhúng model AI nặng hàng trăm MB vào máy, dữ liệu lưu cục bộ bằng Room SQLite, chỉ bật GPS khi chạy bộ, đếm bước bằng cảm biến phần cứng.

---

## 2. Quy chuẩn Ngôn ngữ & Giao diện (RẤT QUAN TRỌNG)

### A. Ngôn ngữ hiển thị (Viet–Eng tự nhiên)
- Câu văn giao tiếp, giải thích, hướng dẫn phổ thông dùng **Tiếng Việt tự nhiên**.
- Giữ nguyên **tiếng Anh** đối với các từ khóa / thuật ngữ chuyên ngành hoặc UX quen thuộc để ngắn gọn và đúng nghĩa, ví dụ:
  - `Calories`, `Protein`, `Carbs`, `Fat`, `Fiber`, `Macro`, `BMR`, `TDEE`, `BMI`
  - `Cut`, `Lean Bulk`, `Maintain`, `Body Recomp`
  - `Dashboard`, `AI Scan`, `Food DB`, `Settings`, `Workout`, `MET`, `HIIT`, `Target`, `Burned`
  - Độ tin cậy AI: `High`, `Medium`, `Low`.

### B. Phong cách thiết kế UI: **Neumorphism (Soft UI)**
- **Tuyệt đối giữ đồng bộ phong cách Neumorphism** cho mọi màn hình và component mới; không dùng `Card` phẳng Material mặc định lạc tông.
- Bảng màu chuẩn trong `com.hencalo.ui.theme.Color.kt` (`NeuColors`):
  - Nền & bề mặt thống nhất: `#E8EEF5` (`NeuColors.Background`, `NeuColors.Surface`)
  - Bề mặt lõm (inset): `#E1E8F1` (`NeuColors.SurfaceInset`)
  - Dual shadows: sáng `#FFFFFF` (`ShadowLight`), tối `#C1CDDC` (`ShadowDark`)
  - Điểm nhấn chủ đạo: Emerald `#10B981` / `#059669`
  - Màu Macro: Protein `#F43F5E`, Carbs `#F59E0B`, Fat `#6366F1`, Water `#0EA5E9`
  - Chữ độ tương phản cao: `#1E293B` (`TextPrimary`), `#5A6B82` (`TextSecondary`).
- Luôn tái sử dụng các modifier & component có sẵn trong `com.hencalo.ui.theme`:
  - Modifiers: `Modifier.neuRaised(...)`, `Modifier.neuInset(...)`
  - Components: `NeuCard`, `NeuButton`, `NeuIconButton`, `NeuChip`, `NeuTextField`, `NeuMacroBar`, `NeuCalorieRing`.

---

## 3. Kiến trúc kỹ thuật: Hybrid Kotlin (Jetpack Compose) + Rust Core (UniFFI)

Dự án chia thành 2 tầng rõ ràng:

### Tầng 1: Rust Core Library (`rust-core/`, crate `hen-calo-core`)
Chịu trách nhiệm toàn bộ tính toán khoa học, xử lý ảnh, kiểm duyệt dữ liệu AI, lọc GPS và tìm kiếm offline:
- `src/nutrition.rs`:
  - `calculate_daily_targets(bio: UserBiometrics)` — Mifflin-St Jeor & Katch-McArdle (khi có `% body fat`), sàn an toàn calo (`1500` nam / `1200` nữ), chia Macro theo chuẩn thể hình, tính nước uống, BMI chuẩn Châu Á.
  - `calculate_adaptive_tdee_adjustment(...)` — đối chiếu trung bình cân nặng 7 ngày giữa 2 tuần với lượng calo nạp để đề xuất điều chỉnh `±100–150 kcal`.
- `src/activity.rs`:
  - `analyze_run_track(raw_points: Vec<GpsPoint>, user_weight_kg: f64)` — lọc nhiễu GPS (accuracy & spike speed), tính khoảng cách Haversine 3D, elevation gain, splits từng km, calo theo công thức ACSM.
  - `calculate_activity_calories(activity: ActivityType, duration_minutes: u32, user_weight_kg: f64)` — tính calo cho 9 bộ môn theo bảng MET.
  - `estimate_step_calories(steps: u32, user_weight_kg: f64, height_cm: f64)` — quy đổi số bước chân phần cứng ra calo.
- `src/ai_parser.rs`:
  - `preprocess_meal_image(raw_bytes, max_dimension, jpeg_quality)` — resize <= 1024px và nén JPEG (~120KB) trước khi gửi Vision AI.
  - `build_meal_analysis_prompt(goal, remaining_calories)` — dựng prompt tiếng Việt + thuật ngữ tiếng Anh yêu cầu Structured JSON.
  - `parse_and_validate_meal_json(raw_response)` — tách JSON (kể cả khi bị bọc markdown fence), kiểm tra outlier và cân chỉnh Calories khớp với `4*P + 4*C + 9*F`.
  - `scale_food_item(item, multiplier)` — scale khẩu phần khi kéo slider `0.5x–2.0x`.
- `src/food_db.rs`:
  - `search_food_catalog(query, category_filter, limit)` — ~65+ món ăn Việt Nam & fitness offline kèm tìm kiếm fuzzy không dấu (vd `"com tam suon"`, `"uc ga"`).
- `src/error.rs`:
  - `CoreError` (`InvalidInput`, `ImageProcessing`, `AiParseError`). **Lưu ý UniFFI**: các variant dùng trường `reason: String` (KHÔNG đổi sang `message` vì sẽ đụng `Throwable.message` trong Kotlin).

**Quy trình khi có chỉnh sửa code trong `rust-core/`**:
- File `android-app/app/src/main/java/com/hencalo/core/hen_calo_core.kt` và các file `.so` trong `android-app/app/src/main/jniLibs/` là **auto-generated**, không sửa tay.
- Nếu sửa Rust, chạy `cd rust-core && cargo test` rồi chạy `./scripts/build_rust_android.sh` để sinh lại `.so` và bindings Kotlin.

### Tầng 2: Android App (`android-app/`, Kotlin + Jetpack Compose + Material 3)
- **Local DB (Offline-First)**: Room (`HenCaloDatabase`, `Entities.kt`, `Daos.kt`) + DataStore (`SettingsStore.kt`).
- **AI Provider (Pluggable)**: `AiProvider` interface + `GeminiAiProvider` (mặc định gọi **Gemini 2.5 Flash** qua OkHttp & Kotlinx Serialization; người dùng tự nhập API Key trong màn hình Settings hoặc `local.properties`).
- **Repository & State**: `HenCaloRepository` kết nối Room + Rust Core (`com.hencalo.core.*`) + `AiProvider`; `MainViewModel` quản lý `StateFlow`.
- **UI Screens hiện có**:
  - `OnboardingScreen`: Nhập chỉ số cơ thể, chọn mục tiêu, xem trước chỉ số `BMR / TDEE / Macro` real-time từ Rust.
  - `DashboardScreen`: Vòng tròn `Calories`, 3 thanh `Macro`, `Water` (+250ml / Undo), check-in cân nặng, log `Workout` nhanh (MET Rust Engine), `AI Nutrition Coach` gợi ý bữa tiếp theo, nhật ký bữa ăn theo ngày.
  - `AiFoodScannerScreen`: CameraX chụp trực tiếp + Gallery Picker -> nén ảnh bằng Rust -> Gemini 2.5 Flash phân tích từng món -> màn hình chỉnh khẩu phần (`0.5x–2.0x` slider) -> Lưu.
  - `FoodSearchScreen`: Tìm kiếm món Việt offline không dấu + Manual Entry.
  - `SettingsScreen`: Lưu Gemini API Key, chọn model (`gemini-2.5-flash`, `gemini-2.5-flash-lite`, `gemini-2.0-flash`), xem/sửa hồ sơ, kiểm tra phiên bản Rust Core.

---

## 4. Hiện trạng & Lộ trình phát triển

### Đã hoàn thành (Phase 1 & Phase 2 MVP)
- Rust Core (`hen-calo-core`) hoàn chỉnh các module `nutrition`, `activity`, `ai_parser`, `food_db` (13/13 unit tests pass).
- Biên dịch sẵn `.so` cho `arm64-v8a`, `armeabi-v7a`, `x86_64` và Kotlin bindings trong repo.
- Hoàn thiện MVP Android Neumorphism: Onboarding, Dashboard, AI Food Scanner (CameraX + Gallery + Portion Slider), Offline Food DB, AI Quick Meal Suggestion, Quick MET Workout, Water & Weight Log, Settings.

### Kế hoạch tiếp theo cần phát triển (Phase 3 & Phase 4)
1. **Phase 3 — Chạy bộ GPS, Step Counter & AI Workout Coach**:
   - **GPS Running Tracker chạy nền**: `RunTrackingService` (`ForegroundService` type `location`) dùng `FusedLocationProviderClient`, hiển thị bản đồ lộ trình miễn phí bằng **osmdroid (OpenStreetMap)** (không dùng Google Maps API trả phí). Khi kết thúc buổi chạy, đẩy toàn bộ tọa độ `GpsPoint` sang hàm Rust `analyze_run_track(...)` (đã có sẵn!) để lấy quãng đường, pace, elevation, splits từng km và calories đốt cháy chuẩn ACSM, rồi lưu vào Room và cộng vào Dashboard.
   - **Hardware Step Counter**: Lắng nghe `Sensor.TYPE_STEP_COUNTER` (tiết kiệm pin, không bật GPS) -> gọi hàm Rust `estimate_step_calories(...)` để hiển thị số bước chân và calories đi bộ hàng ngày trên Dashboard.
   - **AI Workout Coach**: Màn hình tạo lịch tập bằng Gemini AI dựa theo mục tiêu (`Cut`, `Lean Bulk`, `5K Running`), địa điểm (`Home No-Equipment` / `Gym`), thời gian (`15/30/45 phút`) và lưu ý chấn thương; kèm **Workout Timer** đếm hiệp/nghỉ và tự động log calo tiêu hao khi hoàn thành.
2. **Phase 4 — Progress Analytics, Adaptive TDEE & AI Weekly Check-in**:
   - Màn hình **Progress**: Biểu đồ xu hướng cân nặng & Calories 7/30 ngày theo phong cách Neumorphism.
   - Kích hoạt **Adaptive TDEE**: gọi hàm Rust `calculate_adaptive_tdee_adjustment(...)` (đã có sẵn!) mỗi tuần để gợi ý điều chỉnh Target Calories thông minh.
   - **AI Weekly Health Check-in & Context-Aware Chat**: Tổng kết dữ liệu 7 ngày để Gemini phân tích và cho phép hỏi đáp trực tiếp dựa trên hồ sơ + nhật ký hôm nay.

---

## 5. Hướng dẫn kiểm thử cho Agent
- Sau khi sửa code Android:
  ```bash
  cd android-app
  ./gradlew testDebugUnitTest assembleDebug
  ```
- Sau khi sửa code Rust:
  ```bash
  cd rust-core && cargo test
  cd .. && ./scripts/build_rust_android.sh
  ```
- Khi người dùng yêu cầu build/debug trên thiết bị thật qua Android Studio, luôn kiểm tra `Logcat` tag liên quan tới `HenCalo`, `CameraX`, `GeminiAiProvider`, hoặc `Uniffi`.
