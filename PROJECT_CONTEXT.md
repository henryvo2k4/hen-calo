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

### B. Phong cách thiết kế UI: **Neumorphism (Soft UI) + Bố cục tinh gọn chuẩn Astryx**
- **Tuyệt đối giữ đồng bộ phong cách Neumorphism (Soft UI)** cho mọi màn hình và component mới; không dùng Material Card phẳng mặc định và **hạn chế tối đa màu mè** (chỉ giữ nền đơn sắc dịu `#E8EEF5` và 1 màu điểm nhấn chính Emerald).
- **Quy tắc bố cục học hỏi từ Astryx Design System & các app dinh dưỡng chuẩn thị trường (Yazio / MacroFactor)**:
  - **Frame-first & Dense rows vs Cards**: Dữ liệu dạng danh sách dày (nhật ký bữa ăn, danh sách món trong Food DB, bảng thông số) hiển thị dạng các hàng gọn gàng phân tách bởi đường kẻ mảnh (`NeuColors.Divider`) bên trong cùng một khối `NeuCard`, không bọc mỗi dòng một thẻ nổi riêng rẽ gây rối mắt.
  - **Nhóm theo Section rõ ràng** ở màn hình Settings (tiêu đề nhỏ phía trên, nội dung nhóm trong khối sạch, ẩn bớt form nhập phụ vào mục mở rộng).
- Bảng màu chuẩn trong `com.hencalo.ui.theme.Color.kt` (`NeuColors`):
  - Nền chủ đạo: `#E8EEF5` (`Background`, `Surface`), bề mặt lõm `#E0E7F1` (`SurfaceInset`), đường phân cách mảnh `Divider` (`#3394A3B8`)
  - Bóng sáng `#FFFFFF`, bóng tối `#C1CDDC` / `#B3C2D6`
  - Điểm nhấn chủ đạo duy nhất: Emerald `#10B981` / `#059669`
  - Chỉ báo Macro tiết chế (dùng trên thanh tiến độ mảnh): Protein `#E11D48`, Carbs `#D97706`, Fat `#4F46E5`, Water `#0284C7`
  - Chữ độ tương phản cao: `#1E293B` (`TextPrimary`), `#52637A` (`TextSecondary`), `#7D8FA6` (`TextMuted`).
- Luôn tái sử dụng các modifier & component có sẵn trong `com.hencalo.ui.theme`:
  - Modifiers: `Modifier.neuRaised(...)`, `Modifier.neuInset(...)`
  - Components: `NeuCard`, `NeuButton`, `NeuIconButton`, `NeuChip`, `NeuTextField`, `NeuMacroBar` (hỗ trợ `compact = true` cho lưới 3 cột), `NeuCalorieRing`.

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

### Đã hoàn thành (Phase 1, Phase 2, Phase 3 & Phase 4)
- **Phase 1 & 2 (Core & MVP)**:
  - Rust Core (`hen-calo-core`) hoàn chỉnh các module `nutrition`, `activity`, `ai_parser`, `food_db` (13/13 unit tests pass), biên dịch sẵn `.so` cho `arm64-v8a`, `armeabi-v7a`, `x86_64`.
  - MVP Android Neumorphism + bố cục tinh gọn chuẩn Astryx: Onboarding, Dashboard, AI Food Scanner (CameraX + Gallery + Portion Slider), Offline Food DB, AI Quick Meal Suggestion, AI Personal Memory tự học thói quen, Firebase Cloud Sync, Quick MET Workout, Water & Weight Log, Settings.
- **Phase 3 — Chạy bộ GPS, Step Counter & AI Workout Coach**:
  - **GPS Running Tracker chạy nền**: `RunTrackingService` (`ForegroundService` type `location`) + `FusedLocationProviderClient` + bản đồ miễn phí **osmdroid (OpenStreetMap)** trong `WorkoutScreen`. Khi kết thúc, đẩy tọa độ `GpsPoint` sang hàm Rust `analyzeRunTrack(...)` lấy quãng đường, pace, elevation, splits từng km & calories chuẩn ACSM, lưu Room (`RunSessionEntity` + `ActivityLogEntity`) và cộng thẳng vào Dashboard & Cloud.
  - **Hardware Step Counter**: `StepCounterManager` dùng cảm biến phần cứng `Sensor.TYPE_STEP_COUNTER` (tiết kiệm pin, không dùng GPS) -> gọi Rust `estimateStepCalories(...)` hiển thị bước chân & calories đi bộ ngay trên Dashboard.
  - **AI Workout Coach + Interactive Timer**: Tạo lịch tập JSON có cấu trúc bằng Gemini (mục tiêu `Cut` / `Lean Bulk` / `5K Running` / `Body Recomp`, địa điểm `Home` / `Gym`, thời lượng `15/30/45 phút`, ghi chú chấn thương), checklist đếm set, đồng hồ đếm ngược thời gian nghỉ tích hợp, và tự động tính/log calories qua Rust `calculateActivityCalories(...)`.
- **Phase 4 — Progress Analytics, Adaptive TDEE & AI Weekly Check-in**:
  - Màn hình **Progress** (`ProgressScreen`): Biểu đồ xu hướng cân nặng (Line Chart) & Calories hàng ngày (Bar Chart) vẽ bằng Jetpack Compose `Canvas` phong cách Neumorphism + bảng chỉ số KPI.
  - **Adaptive TDEE (Rust Engine)**: Tự động đối chiếu cân nặng & Calories thực tế qua hàm Rust `calculateAdaptiveTdeeAdjustment(...)`, gợi ý điều chỉnh `±100–150 kcal` kèm nút **"Áp dụng Target mới"** 1 chạm.
  - **AI Weekly/Monthly Check-in & Context-Aware Chat**: Phân tích tổng kết kỳ bằng Gemini và khung hỏi đáp trực tiếp hiểu rõ hồ sơ, bữa ăn hôm nay, bước chân, vận động & `AI Personal Memory`.
- **Phase 5 — Health Connect / Samsung Health Sync, Lưu Ảnh Bữa Ăn & Báo Cáo Tuần/Tháng**:
  - **Health Connect & Samsung Health (2 chiều)**: Tích hợp `androidx.health.connect:connect-client:1.1.0` (`HealthConnectManager`, `HealthConnectRationaleActivity`, manifest permissions + Android 14+ `ViewPermissionUsageActivity` alias). Đọc bước chân, cân nặng, bài tập & Calories tiêu thụ từ Health Connect (tự đồng bộ Samsung Health, Google Fit, smartwatch), đồng thời ghi ngược bữa ăn (`NutritionRecord`), nước uống (`HydrationRecord`), cân nặng (`WeightRecord`) và tập luyện (`ExerciseSessionRecord` + `ActiveCaloriesBurnedRecord`) từ HenCalo lên Health Connect.
  - **Lưu ảnh bữa ăn (Local + Firebase Storage)**: Room DB `v3 -> v4` (`MIGRATION_3_4`) thêm `photoPath` và `photoRemoteUrl` cho `MealEntryEntity`. `MealPhotoStorage` lưu ảnh JPEG đã nén bởi Rust vào `filesDir/meal_photos/`; `FirebaseSyncManager` tải lên/tải xuống/xóa trên Firebase Storage (`users/{uid}/meal_photos/{dateKey}_{createdAtMs}.jpg`, kèm `storage.rules`). Hiển thị thumbnail + lightbox phóng to ngay trong nhật ký bữa ăn trên `DashboardScreen` và bộ sưu tập ảnh bữa ăn trong `ProgressScreen`.
  - **Báo cáo thống kê Tuần & Tháng (`PeriodReportCalculator`)**: Chọn kỳ `Báo cáo Tuần` (Thứ 2 – Chủ nhật) hoặc `Báo cáo Tháng`, điều hướng `<` / `>` giữa các kỳ, tính tỷ lệ đạt mục tiêu (Adherence %), so sánh với kỳ trước, thanh tỷ trọng năng lượng Macro (`Protein / Carbs / Fat`), Top món ăn thường dùng, bộ sưu tập ảnh bữa ăn theo kỳ, biểu đồ đồng bộ theo kỳ, AI nhận xét kỳ và nút chia sẻ báo cáo qua Android Share Sheet (`Intent.ACTION_SEND`).
- **Phase 6 — Nhóm Gia Đình & Đồng Bộ Bữa Ăn / Hoạt Động (Family Sync)**:
  - **Nhóm Gia Đình (`families` Firestore collection + `firestore.rules` + `storage.rules`)**: Tạo nhóm gia đình mới (sinh mã mời 6 ký tự dễ đọc) hoặc tham gia bằng mã mời ngay lúc **Onboarding / Tạo tài khoản** (`OnboardingScreen`) hoặc trong **Settings → Nhóm Gia Đình** (`SettingsScreen`), kèm sao chép/chia sẻ mã mời và danh sách thành viên.
  - **Đồng bộ bữa ăn & vận động thời gian thực**: Chọn thành viên cùng ăn/cùng tập qua component `FamilyMemberSyncPicker` trong `AI Food Scanner`, `Food DB` (kể cả Tự nhập), `Quick Workout`, `AI Workout Coach` và `GPS Run`. Chỉ cần 1 người chụp bữa ăn, ảnh (qua Firebase Storage hoặc thumbnail nén nhúng an toàn) & Macro sẽ tự động đồng bộ về máy các thành viên được chọn qua Firestore Snapshot Listener; đối với hoạt động thể thao, máy mỗi thành viên tự tính lại Calories theo đúng cân nặng cá nhân bằng Rust Core. Room DB nâng `v4 -> v5` (`MIGRATION_4_5`) thêm `sharedByName` và bảng chống trùng lặp `applied_family_events`.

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
