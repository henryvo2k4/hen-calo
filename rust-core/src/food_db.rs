#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FoodCategory {
    VietnameseDish,
    RiceAndNoodles,
    Protein,
    Vegetable,
    Fruit,
    Drink,
    Snack,
    DairyAndGrains,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct FoodCatalogItem {
    pub id: String,
    pub name: String,
    pub serving_label: String,
    pub serving_grams: u32,
    pub calories: u32,
    pub protein_g: f64,
    pub carbs_g: f64,
    pub fat_g: f64,
    pub fiber_g: f64,
    pub category: FoodCategory,
}

struct RawCatalogEntry {
    id: &'static str,
    name: &'static str,
    serving_label: &'static str,
    serving_grams: u32,
    calories: u32,
    protein_g: f64,
    carbs_g: f64,
    fat_g: f64,
    fiber_g: f64,
    category: FoodCategory,
    aliases: &'static str,
}

/// Curated offline catalog of popular Vietnamese dishes and everyday fitness foods.
/// Values are grounded in Vietnamese Food Composition Table (Viện Dinh Dưỡng) & USDA FoodData Central.
const FOOD_CATALOG: &[RawCatalogEntry] = &[
    // --- Vietnamese Dishes ---
    RawCatalogEntry { id: "vn_pho_bo_tai", name: "Phở bò tái", serving_label: "1 tô vừa", serving_grams: 480, calories: 450, protein_g: 28.0, carbs_g: 58.0, fat_g: 11.0, fiber_g: 2.0, category: FoodCategory::VietnameseDish, aliases: "pho bo tai chin nam" },
    RawCatalogEntry { id: "vn_pho_ga", name: "Phở gà ta", serving_label: "1 tô vừa", serving_grams: 460, calories: 410, protein_g: 27.0, carbs_g: 56.0, fat_g: 8.5, fiber_g: 2.0, category: FoodCategory::VietnameseDish, aliases: "pho ga" },
    RawCatalogEntry { id: "vn_bun_bo_hue", name: "Bún bò Huế", serving_label: "1 tô vừa", serving_grams: 520, calories: 560, protein_g: 30.0, carbs_g: 62.0, fat_g: 20.0, fiber_g: 3.0, category: FoodCategory::VietnameseDish, aliases: "bun bo hue" },
    RawCatalogEntry { id: "vn_com_tam_suon", name: "Cơm tấm sườn nướng", serving_label: "1 đĩa", serving_grams: 380, calories: 620, protein_g: 30.0, carbs_g: 74.0, fat_g: 22.0, fiber_g: 2.5, category: FoodCategory::VietnameseDish, aliases: "com tam suon nuong" },
    RawCatalogEntry { id: "vn_com_tam_sbc", name: "Cơm tấm sườn bì chả", serving_label: "1 đĩa đầy đủ", serving_grams: 460, calories: 760, protein_g: 38.0, carbs_g: 80.0, fat_g: 31.0, fiber_g: 3.0, category: FoodCategory::VietnameseDish, aliases: "com tam suon bi cha trung" },
    RawCatalogEntry { id: "vn_bun_cha", name: "Bún chả Hà Nội", serving_label: "1 suất", serving_grams: 450, calories: 580, protein_g: 28.0, carbs_g: 68.0, fat_g: 21.0, fiber_g: 4.0, category: FoodCategory::VietnameseDish, aliases: "bun cha ha noi" },
    RawCatalogEntry { id: "vn_bun_thit_nuong", name: "Bún thịt nướng", serving_label: "1 tô", serving_grams: 420, calories: 510, protein_g: 25.0, carbs_g: 66.0, fat_g: 15.0, fiber_g: 4.5, category: FoodCategory::VietnameseDish, aliases: "bun thit nuong cha gio" },
    RawCatalogEntry { id: "vn_bun_rieu", name: "Bún riêu cua", serving_label: "1 tô vừa", serving_grams: 480, calories: 430, protein_g: 22.0, carbs_g: 56.0, fat_g: 12.5, fiber_g: 3.5, category: FoodCategory::VietnameseDish, aliases: "bun rieu cua oc" },
    RawCatalogEntry { id: "vn_hu_tieu_nam_vang", name: "Hủ tiếu Nam Vang", serving_label: "1 tô", serving_grams: 470, calories: 460, protein_g: 24.0, carbs_g: 60.0, fat_g: 13.0, fiber_g: 2.5, category: FoodCategory::VietnameseDish, aliases: "hu tieu nam vang kho nuoc" },
    RawCatalogEntry { id: "vn_mi_quang", name: "Mì Quảng gà / tôm thịt", serving_label: "1 tô", serving_grams: 450, calories: 520, protein_g: 26.0, carbs_g: 62.0, fat_g: 18.0, fiber_g: 4.0, category: FoodCategory::VietnameseDish, aliases: "mi quang" },
    RawCatalogEntry { id: "vn_banh_mi_thit", name: "Bánh mì thịt nguội / thập cẩm", serving_label: "1 ổ", serving_grams: 210, calories: 460, protein_g: 18.0, carbs_g: 54.0, fat_g: 18.5, fiber_g: 3.0, category: FoodCategory::VietnameseDish, aliases: "banh mi thit pate" },
    RawCatalogEntry { id: "vn_banh_mi_op_la", name: "Bánh mì ốp la (2 trứng)", serving_label: "1 ổ", serving_grams: 220, calories: 420, protein_g: 20.0, carbs_g: 48.0, fat_g: 16.0, fiber_g: 2.5, category: FoodCategory::VietnameseDish, aliases: "banh mi op la trung" },
    RawCatalogEntry { id: "vn_banh_cuon", name: "Bánh cuốn chả lụa", serving_label: "1 đĩa", serving_grams: 300, calories: 390, protein_g: 16.0, carbs_g: 56.0, fat_g: 11.0, fiber_g: 1.5, category: FoodCategory::VietnameseDish, aliases: "banh cuon nong cha lua" },
    RawCatalogEntry { id: "vn_goi_cuon", name: "Gỏi cuốn tôm thịt", serving_label: "2 cuốn + tương", serving_grams: 180, calories: 210, protein_g: 12.0, carbs_g: 28.0, fat_g: 5.0, fiber_g: 2.5, category: FoodCategory::VietnameseDish, aliases: "goi cuon tom thit" },
    RawCatalogEntry { id: "vn_xoi_ga", name: "Xôi gà xé", serving_label: "1 hộp vừa", serving_grams: 260, calories: 490, protein_g: 22.0, carbs_g: 68.0, fat_g: 14.0, fiber_g: 2.0, category: FoodCategory::VietnameseDish, aliases: "xoi ga xe" },
    RawCatalogEntry { id: "vn_chao_ga", name: "Cháo gà", serving_label: "1 tô", serving_grams: 400, calories: 290, protein_g: 20.0, carbs_g: 38.0, fat_g: 6.0, fiber_g: 1.5, category: FoodCategory::VietnameseDish, aliases: "chao ga chao thit bam" },
    RawCatalogEntry { id: "vn_thit_kho_trung", name: "Thịt kho hột vịt", serving_label: "1 phần (2 miếng + 1 trứng)", serving_grams: 160, calories: 340, protein_g: 21.0, carbs_g: 6.0, fat_g: 25.0, fiber_g: 0.0, category: FoodCategory::VietnameseDish, aliases: "thit kho tau trung vit" },
    RawCatalogEntry { id: "vn_ca_kho_to", name: "Cá kho tộ", serving_label: "1 khúc (120g)", serving_grams: 120, calories: 220, protein_g: 24.0, carbs_g: 7.0, fat_g: 10.5, fiber_g: 0.0, category: FoodCategory::VietnameseDish, aliases: "ca kho to ca loc basa" },
    RawCatalogEntry { id: "vn_canh_chua", name: "Canh chua cá lóc", serving_label: "1 chén lớn", serving_grams: 280, calories: 145, protein_g: 14.0, carbs_g: 12.0, fat_g: 4.5, fiber_g: 2.5, category: FoodCategory::VietnameseDish, aliases: "canh chua ca" },
    RawCatalogEntry { id: "vn_com_ga_xoi_mo", name: "Cơm gà xối mỡ", serving_label: "1 đĩa", serving_grams: 400, calories: 690, protein_g: 32.0, carbs_g: 76.0, fat_g: 28.0, fiber_g: 2.0, category: FoodCategory::VietnameseDish, aliases: "com ga xoi mo" },
    RawCatalogEntry { id: "vn_bun_dau_mam_tom", name: "Bún đậu mắm tôm", serving_label: "1 mẹt vừa", serving_grams: 480, calories: 720, protein_g: 32.0, carbs_g: 64.0, fat_g: 36.0, fiber_g: 4.0, category: FoodCategory::VietnameseDish, aliases: "bun dau mam tom cha com" },
    RawCatalogEntry { id: "vn_bo_luc_lac", name: "Bò lúc lắc", serving_label: "1 phần (150g bò)", serving_grams: 180, calories: 310, protein_g: 31.0, carbs_g: 9.0, fat_g: 16.0, fiber_g: 1.5, category: FoodCategory::VietnameseDish, aliases: "bo luc lac" },

    // --- Rice, Noodles & Carbs ---
    RawCatalogEntry { id: "carb_com_trang", name: "Cơm trắng", serving_label: "1 chén vừa (150g)", serving_grams: 150, calories: 195, protein_g: 4.0, carbs_g: 43.0, fat_g: 0.4, fiber_g: 0.6, category: FoodCategory::RiceAndNoodles, aliases: "white rice com trang" },
    RawCatalogEntry { id: "carb_gao_lut", name: "Cơm gạo lứt", serving_label: "1 chén vừa (150g)", serving_grams: 150, calories: 168, protein_g: 3.9, carbs_g: 35.0, fat_g: 1.3, fiber_g: 2.7, category: FoodCategory::RiceAndNoodles, aliases: "brown rice gao lut eat clean" },
    RawCatalogEntry { id: "carb_khoai_lang", name: "Khoai lang luộc / hấp", serving_label: "1 củ vừa (150g)", serving_grams: 150, calories: 130, protein_g: 2.4, carbs_g: 30.0, fat_g: 0.2, fiber_g: 4.5, category: FoodCategory::RiceAndNoodles, aliases: "sweet potato khoai lang mat" },
    RawCatalogEntry { id: "carb_yen_mach", name: "Yến mạch cán dẹt (Oats)", serving_label: "50g khô", serving_grams: 50, calories: 190, protein_g: 6.7, carbs_g: 33.0, fat_g: 3.5, fiber_g: 5.0, category: FoodCategory::DairyAndGrains, aliases: "oatmeal yen mach" },
    RawCatalogEntry { id: "carb_banh_mi_nguyen_cam", name: "Bánh mì đen / nguyên cám", serving_label: "2 lát (70g)", serving_grams: 70, calories: 175, protein_g: 7.5, carbs_g: 30.0, fat_g: 2.5, fiber_g: 4.8, category: FoodCategory::DairyAndGrains, aliases: "whole wheat bread banh mi den" },
    RawCatalogEntry { id: "carb_bun_tuoi", name: "Bún tươi", serving_label: "150g", serving_grams: 150, calories: 165, protein_g: 2.6, carbs_g: 38.0, fat_g: 0.2, fiber_g: 0.6, category: FoodCategory::RiceAndNoodles, aliases: "rice vermicelli bun tuoi" },
    RawCatalogEntry { id: "carb_mi_goi", name: "Mì gói ăn liền", serving_label: "1 gói (75g)", serving_grams: 75, calories: 350, protein_g: 7.0, carbs_g: 50.0, fat_g: 13.5, fiber_g: 2.0, category: FoodCategory::RiceAndNoodles, aliases: "instant noodles mi tom hao hao" },
    RawCatalogEntry { id: "carb_bap_luoc", name: "Bắp (Ngô) luộc", serving_label: "1 trái vừa (160g)", serving_grams: 160, calories: 145, protein_g: 4.8, carbs_g: 31.0, fat_g: 1.8, fiber_g: 3.6, category: FoodCategory::RiceAndNoodles, aliases: "corn bap ngo luoc" },

    // --- High-Protein Staples ---
    RawCatalogEntry { id: "pro_uc_ga", name: "Ức gà áp chảo / luộc (không da)", serving_label: "150g chín", serving_grams: 150, calories: 248, protein_g: 46.5, carbs_g: 0.0, fat_g: 5.4, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "chicken breast uc ga eat clean" },
    RawCatalogEntry { id: "pro_dui_ga", name: "Đùi gà bỏ da luộc/nướng", serving_label: "150g chín", serving_grams: 150, calories: 270, protein_g: 37.5, carbs_g: 0.0, fat_g: 12.0, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "chicken thigh dui ga" },
    RawCatalogEntry { id: "pro_trung_luoc", name: "Trứng gà luộc", serving_label: "1 quả lớn (55g)", serving_grams: 55, calories: 78, protein_g: 6.5, carbs_g: 0.6, fat_g: 5.3, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "boiled egg trung ga luoc" },
    RawCatalogEntry { id: "pro_long_trang_trung", name: "Lòng trắng trứng gà", serving_label: "3 lòng trắng (~100g)", serving_grams: 100, calories: 52, protein_g: 11.0, carbs_g: 0.7, fat_g: 0.2, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "egg whites long trang trung" },
    RawCatalogEntry { id: "pro_thit_bo_nac", name: "Thịt bò nạc áp chảo", serving_label: "150g chín", serving_grams: 150, calories: 285, protein_g: 41.0, carbs_g: 0.0, fat_g: 12.5, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "lean beef steak thit bo" },
    RawCatalogEntry { id: "pro_thit_heo_nac", name: "Thịt thăn heo luộc", serving_label: "120g chín", serving_grams: 120, calories: 205, protein_g: 32.0, carbs_g: 0.0, fat_g: 7.5, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "pork loin thit heo nac luoc" },
    RawCatalogEntry { id: "pro_ca_hoi", name: "Cá hồi áp chảo (Salmon)", serving_label: "150g chín", serving_grams: 150, calories: 310, protein_g: 33.0, carbs_g: 0.0, fat_g: 19.0, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "salmon ca hoi" },
    RawCatalogEntry { id: "pro_ca_ro_phi", name: "Cá rô phi / Cá basa hấp", serving_label: "150g", serving_grams: 150, calories: 190, protein_g: 35.0, carbs_g: 0.0, fat_g: 4.5, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "tilapia basa ca hap" },
    RawCatalogEntry { id: "pro_tom_luoc", name: "Tôm luộc bóc vỏ", serving_label: "100g", serving_grams: 100, calories: 99, protein_g: 24.0, carbs_g: 0.2, fat_g: 0.3, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "shrimp tom luoc" },
    RawCatalogEntry { id: "pro_dau_hu", name: "Đậu hũ trắng (Tofu)", serving_label: "1 miếng (150g)", serving_grams: 150, calories: 115, protein_g: 12.0, carbs_g: 3.0, fat_g: 6.5, fiber_g: 0.8, category: FoodCategory::Protein, aliases: "tofu dau hu dau phu" },
    RawCatalogEntry { id: "pro_whey", name: "Whey Protein Isolate", serving_label: "1 muỗng (30g)", serving_grams: 30, calories: 115, protein_g: 25.0, carbs_g: 1.5, fat_g: 0.5, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "whey protein shake" },
    RawCatalogEntry { id: "pro_cha_lua", name: "Chả lụa (Giò lụa)", serving_label: "100g", serving_grams: 100, calories: 230, protein_g: 18.0, carbs_g: 4.0, fat_g: 15.5, fiber_g: 0.0, category: FoodCategory::Protein, aliases: "gio lua cha lua" },

    // --- Vegetables ---
    RawCatalogEntry { id: "veg_rau_muong_luoc", name: "Rau muống luộc", serving_label: "1 đĩa vừa (150g)", serving_grams: 150, calories: 35, protein_g: 3.8, carbs_g: 4.5, fat_g: 0.3, fiber_g: 3.0, category: FoodCategory::Vegetable, aliases: "water spinach rau muong luoc" },
    RawCatalogEntry { id: "veg_rau_muong_xao", name: "Rau muống xào tỏi", serving_label: "1 đĩa vừa (180g)", serving_grams: 180, calories: 135, protein_g: 4.2, carbs_g: 7.0, fat_g: 10.0, fiber_g: 3.2, category: FoodCategory::Vegetable, aliases: "rau muong xao toi" },
    RawCatalogEntry { id: "veg_bong_cai_xanh", name: "Bông cải xanh luộc (Broccoli)", serving_label: "150g", serving_grams: 150, calories: 52, protein_g: 3.6, carbs_g: 10.5, fat_g: 0.6, fiber_g: 4.9, category: FoodCategory::Vegetable, aliases: "broccoli bong cai xanh sup lo" },
    RawCatalogEntry { id: "veg_salad", name: "Salad rau trộn dầu giấm", serving_label: "1 tô vừa (200g)", serving_grams: 200, calories: 110, protein_g: 2.5, carbs_g: 10.0, fat_g: 7.0, fiber_g: 4.0, category: FoodCategory::Vegetable, aliases: "salad xa lach rau tron" },
    RawCatalogEntry { id: "veg_dua_leo", name: "Dưa leo (Dưa chuột)", serving_label: "1 trái (150g)", serving_grams: 150, calories: 22, protein_g: 1.0, carbs_g: 5.0, fat_g: 0.2, fiber_g: 1.0, category: FoodCategory::Vegetable, aliases: "cucumber dua leo dua chuot" },

    // --- Fruits ---
    RawCatalogEntry { id: "frt_chuoi", name: "Chuối chín", serving_label: "1 quả vừa (120g)", serving_grams: 120, calories: 105, protein_g: 1.3, carbs_g: 27.0, fat_g: 0.4, fiber_g: 3.1, category: FoodCategory::Fruit, aliases: "banana chuoi su gia" },
    RawCatalogEntry { id: "frt_tao", name: "Táo (Apple)", serving_label: "1 quả vừa (180g)", serving_grams: 180, calories: 95, protein_g: 0.5, carbs_g: 25.0, fat_g: 0.3, fiber_g: 4.4, category: FoodCategory::Fruit, aliases: "apple tao do tao xanh" },
    RawCatalogEntry { id: "frt_bo", name: "Quả bơ (Avocado)", serving_label: "1/2 quả (100g)", serving_grams: 100, calories: 160, protein_g: 2.0, carbs_g: 8.5, fat_g: 14.7, fiber_g: 6.7, category: FoodCategory::Fruit, aliases: "avocado bo sap" },
    RawCatalogEntry { id: "frt_oi", name: "Ổi tươi", serving_label: "1 quả vừa (150g)", serving_grams: 150, calories: 102, protein_g: 3.8, carbs_g: 21.5, fat_g: 1.4, fiber_g: 8.1, category: FoodCategory::Fruit, aliases: "guava oi" },
    RawCatalogEntry { id: "frt_thanh_long", name: "Thanh long", serving_label: "200g", serving_grams: 200, calories: 112, protein_g: 2.4, carbs_g: 26.0, fat_g: 0.4, fiber_g: 6.0, category: FoodCategory::Fruit, aliases: "dragon fruit thanh long" },
    RawCatalogEntry { id: "frt_dua_hau", name: "Dưa hấu", serving_label: "250g", serving_grams: 250, calories: 75, protein_g: 1.5, carbs_g: 19.0, fat_g: 0.4, fiber_g: 1.0, category: FoodCategory::Fruit, aliases: "watermelon dua hau" },
    RawCatalogEntry { id: "frt_xoai", name: "Xoài chín", serving_label: "150g", serving_grams: 150, calories: 90, protein_g: 1.2, carbs_g: 22.5, fat_g: 0.6, fiber_g: 2.4, category: FoodCategory::Fruit, aliases: "mango xoai" },

    // --- Dairy & Healthy Fats ---
    RawCatalogEntry { id: "dai_sua_chua_hy_lap", name: "Sữa chua Hy Lạp không đường (Greek Yogurt)", serving_label: "1 hộp (150g)", serving_grams: 150, calories: 100, protein_g: 15.0, carbs_g: 6.0, fat_g: 1.5, fiber_g: 0.0, category: FoodCategory::DairyAndGrains, aliases: "greek yogurt sua chua hy lap" },
    RawCatalogEntry { id: "dai_sua_tuoi_kd", name: "Sữa tươi không đường", serving_label: "1 hộp (180ml)", serving_grams: 180, calories: 110, protein_g: 5.8, carbs_g: 8.5, fat_g: 5.8, fiber_g: 0.0, category: FoodCategory::DairyAndGrains, aliases: "fresh milk sua tuoi khong duong" },
    RawCatalogEntry { id: "dai_sua_dau_nanh", name: "Sữa đậu nành ít đường", serving_label: "1 hộp (200ml)", serving_grams: 200, calories: 112, protein_g: 6.0, carbs_g: 14.0, fat_g: 3.4, fiber_g: 1.0, category: FoodCategory::DairyAndGrains, aliases: "soy milk sua dau nanh fami" },
    RawCatalogEntry { id: "snk_hanh_nhan", name: "Hạt hạnh nhân rang (Almonds)", serving_label: "1 nắm nhỏ (30g)", serving_grams: 30, calories: 174, protein_g: 6.3, carbs_g: 6.5, fat_g: 15.0, fiber_g: 3.5, category: FoodCategory::Snack, aliases: "almonds hanh nhan" },
    RawCatalogEntry { id: "snk_bo_dau_phong", name: "Bơ đậu phộng tự nhiên (Peanut Butter)", serving_label: "1 muỗng canh (16g)", serving_grams: 16, calories: 95, protein_g: 4.0, carbs_g: 3.2, fat_g: 8.0, fiber_g: 1.2, category: FoodCategory::Snack, aliases: "peanut butter bo dau phong" },

    // --- Drinks & Popular Snacks ---
    RawCatalogEntry { id: "drk_ca_phe_den", name: "Cà phê đen đá không đường", serving_label: "1 ly", serving_grams: 250, calories: 5, protein_g: 0.2, carbs_g: 1.0, fat_g: 0.0, fiber_g: 0.0, category: FoodCategory::Drink, aliases: "black coffee americano ca phe den" },
    RawCatalogEntry { id: "drk_ca_phe_sua", name: "Cà phê sữa đá", serving_label: "1 ly vừa", serving_grams: 280, calories: 165, protein_g: 3.0, carbs_g: 27.0, fat_g: 4.8, fiber_g: 0.0, category: FoodCategory::Drink, aliases: "ca phe sua da bac xiu" },
    RawCatalogEntry { id: "drk_tra_sua", name: "Trà sữa trân châu đường đen (Size M)", serving_label: "1 ly (500ml)", serving_grams: 500, calories: 430, protein_g: 4.0, carbs_g: 74.0, fat_g: 13.0, fiber_g: 0.5, category: FoodCategory::Drink, aliases: "bubble tea milk tea tra sua tran chau" },
    RawCatalogEntry { id: "drk_nuoc_dua", name: "Nước dừa tươi", serving_label: "1 trái (~330ml)", serving_grams: 330, calories: 65, protein_g: 1.5, carbs_g: 15.0, fat_g: 0.5, fiber_g: 1.0, category: FoodCategory::Drink, aliases: "coconut water nuoc dua" },
    RawCatalogEntry { id: "drk_nuoc_ep_cam", name: "Nước cam ép nguyên chất", serving_label: "1 ly (250ml)", serving_grams: 250, calories: 112, protein_g: 1.7, carbs_g: 26.0, fat_g: 0.5, fiber_g: 0.8, category: FoodCategory::Drink, aliases: "orange juice nuoc cam" },
    RawCatalogEntry { id: "snk_banh_trang_tron", name: "Bánh tráng trộn", serving_label: "1 bịch vừa", serving_grams: 180, calories: 380, protein_g: 9.0, carbs_g: 52.0, fat_g: 15.0, fiber_g: 2.0, category: FoodCategory::Snack, aliases: "banh trang tron" },
    RawCatalogEntry { id: "snk_tra_dao", name: "Trà đào cam sả", serving_label: "1 ly size M", serving_grams: 450, calories: 140, protein_g: 0.5, carbs_g: 34.0, fat_g: 0.0, fiber_g: 0.5, category: FoodCategory::Drink, aliases: "peach tea tra dao cam sa" },
];

/// Normalizes Vietnamese text by stripping diacritics and lowercasing for instant fuzzy lookup.
pub fn normalize_vietnamese(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    for ch in input.chars() {
        let mapped = match ch {
            'à' | 'á' | 'ạ' | 'ả' | 'ã' | 'â' | 'ầ' | 'ấ' | 'ậ' | 'ẩ' | 'ẫ' | 'ă' | 'ằ' | 'ắ' | 'ặ' | 'ẳ' | 'ẵ'
            | 'À' | 'Á' | 'Ạ' | 'Ả' | 'Ã' | 'Â' | 'Ầ' | 'Ấ' | 'Ậ' | 'Ẩ' | 'Ẫ' | 'Ă' | 'Ằ' | 'Ắ' | 'Ặ' | 'Ẳ' | 'Ẵ' => 'a',
            'è' | 'é' | 'ẹ' | 'ẻ' | 'ẽ' | 'ê' | 'ề' | 'ế' | 'ệ' | 'ể' | 'ễ'
            | 'È' | 'É' | 'Ẹ' | 'Ẻ' | 'Ẽ' | 'Ê' | 'Ề' | 'Ế' | 'Ệ' | 'Ể' | 'Ễ' => 'e',
            'ì' | 'í' | 'ị' | 'ỉ' | 'ĩ' | 'Ì' | 'Í' | 'Ị' | 'Ỉ' | 'Ĩ' => 'i',
            'ò' | 'ó' | 'ọ' | 'ỏ' | 'õ' | 'ô' | 'ồ' | 'ố' | 'ộ' | 'ổ' | 'ỗ' | 'ơ' | 'ờ' | 'ớ' | 'ợ' | 'ở' | 'ỡ'
            | 'Ò' | 'Ó' | 'Ọ' | 'Ỏ' | 'Õ' | 'Ô' | 'Ồ' | 'Ố' | 'Ộ' | 'Ổ' | 'Ỗ' | 'Ơ' | 'Ờ' | 'Ớ' | 'Ợ' | 'Ở' | 'Ỡ' => 'o',
            'ù' | 'ú' | 'ụ' | 'ủ' | 'ũ' | 'ư' | 'ừ' | 'ứ' | 'ự' | 'ử' | 'ữ'
            | 'Ù' | 'Ú' | 'Ụ' | 'Ủ' | 'Ũ' | 'Ư' | 'Ừ' | 'Ứ' | 'Ự' | 'Ử' | 'Ữ' => 'u',
            'ỳ' | 'ý' | 'ỵ' | 'ỷ' | 'ỹ' | 'Ỳ' | 'Ý' | 'Ỵ' | 'Ỷ' | 'Ỹ' => 'y',
            'đ' | 'Đ' => 'd',
            c => c.to_ascii_lowercase(),
        };
        out.push(mapped);
    }
    out
}

fn to_catalog_item(e: &RawCatalogEntry) -> FoodCatalogItem {
    FoodCatalogItem {
        id: e.id.to_string(),
        name: e.name.to_string(),
        serving_label: e.serving_label.to_string(),
        serving_grams: e.serving_grams,
        calories: e.calories,
        protein_g: e.protein_g,
        carbs_g: e.carbs_g,
        fat_g: e.fat_g,
        fiber_g: e.fiber_g,
        category: e.category,
    }
}

/// Searches the built-in offline food catalog with Vietnamese accent-insensitive token scoring.
#[uniffi::export]
pub fn search_food_catalog(
    query: String,
    category_filter: Option<FoodCategory>,
    limit: u32,
) -> Vec<FoodCatalogItem> {
    let max_results = limit.clamp(1, 100) as usize;
    let norm_query = normalize_vietnamese(query.trim());

    if norm_query.is_empty() {
        return FOOD_CATALOG
            .iter()
            .filter(|e| category_filter.map_or(true, |c| e.category == c))
            .take(max_results)
            .map(to_catalog_item)
            .collect();
    }

    let tokens: Vec<&str> = norm_query.split_whitespace().collect();
    let mut scored: Vec<(i32, &RawCatalogEntry)> = Vec::new();

    for entry in FOOD_CATALOG {
        if let Some(cat) = category_filter {
            if entry.category != cat {
                continue;
            }
        }
        let norm_name = normalize_vietnamese(entry.name);
        let combined = format!("{norm_name} {}", entry.aliases);

        let mut score = 0i32;
        if norm_name == norm_query {
            score += 200;
        } else if norm_name.starts_with(&norm_query) {
            score += 120;
        } else if norm_name.contains(&norm_query) {
            score += 80;
        } else if combined.contains(&norm_query) {
            score += 50;
        }

        let mut matched_tokens = 0;
        for tok in &tokens {
            if norm_name.contains(tok) {
                score += 30;
                matched_tokens += 1;
            } else if entry.aliases.contains(tok) {
                score += 18;
                matched_tokens += 1;
            }
        }

        if matched_tokens == tokens.len() && score > 0 {
            score += 40;
            scored.push((score, entry));
        } else if score >= 30 {
            scored.push((score, entry));
        }
    }

    scored.sort_by(|a, b| b.0.cmp(&a.0).then_with(|| a.1.name.cmp(b.1.name)));
    scored
        .into_iter()
        .take(max_results)
        .map(|(_, e)| to_catalog_item(e))
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_vietnamese_accent_insensitive_search() {
        let res = search_food_catalog("com tam suon".into(), None, 10);
        assert!(!res.is_empty());
        assert!(res[0].id.starts_with("vn_com_tam"));

        let pho = search_food_catalog("phở bò".into(), None, 5);
        assert_eq!(pho[0].id, "vn_pho_bo_tai");

        let chicken = search_food_catalog("uc ga".into(), None, 5);
        assert_eq!(chicken[0].id, "pro_uc_ga");

        let english_alias = search_food_catalog("chicken breast".into(), None, 5);
        assert_eq!(english_alias[0].id, "pro_uc_ga");
    }

    #[test]
    fn test_category_filter() {
        let drinks = search_food_catalog("".into(), Some(FoodCategory::Drink), 20);
        assert!(drinks.len() >= 5);
        assert!(drinks.iter().all(|d| d.category == FoodCategory::Drink));
    }
}
