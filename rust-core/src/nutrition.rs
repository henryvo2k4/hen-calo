use crate::error::CoreError;

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum Gender {
    Male,
    Female,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum ActivityLevel {
    Sedentary,  // Little or no exercise (1.2)
    Light,      // Light exercise 1-3 days/week (1.375)
    Moderate,   // Moderate exercise 3-5 days/week (1.55)
    Active,     // Hard exercise 6-7 days/week (1.725)
    VeryActive, // Physical job or 2x training/day (1.9)
}

impl ActivityLevel {
    pub fn multiplier(self) -> f64 {
        match self {
            ActivityLevel::Sedentary => 1.2,
            ActivityLevel::Light => 1.375,
            ActivityLevel::Moderate => 1.55,
            ActivityLevel::Active => 1.725,
            ActivityLevel::VeryActive => 1.9,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FitnessGoal {
    Cut,        // Giảm mỡ (Safe calorie deficit)
    Maintain,   // Giữ cân
    LeanBulk,   // Tăng cơ sạch (Mild surplus)
    BodyRecomp, // Giảm mỡ tăng cơ đồng thời
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct UserBiometrics {
    pub age: u32,
    pub gender: Gender,
    pub height_cm: f64,
    pub weight_kg: f64,
    pub target_weight_kg: f64,
    pub body_fat_percent: Option<f64>,
    pub activity_level: ActivityLevel,
    pub goal: FitnessGoal,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct DailyNutritionTargets {
    pub bmr: f64,
    pub tdee: f64,
    pub target_calories: u32,
    pub protein_grams: u32,
    pub carbs_grams: u32,
    pub fat_grams: u32,
    pub fiber_grams: u32,
    pub water_ml: u32,
    pub expected_weekly_change_kg: f64,
    pub bmi: f64,
    pub bmi_category: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct AdaptiveAdjustment {
    pub suggested_delta_kcal: i32,
    pub new_target_calories: u32,
    pub actual_weekly_change_kg: f64,
    pub explanation: String,
}

/// Calculates scientifically grounded BMR, TDEE, daily Calories, Macro split,
/// Fiber, Water intake, and BMI.
#[uniffi::export]
pub fn calculate_daily_targets(bio: UserBiometrics) -> Result<DailyNutritionTargets, CoreError> {
    if bio.age < 13 || bio.age > 110 {
        return Err(CoreError::InvalidInput {
            reason: "Tuổi phải nằm trong khoảng 13 - 110.".into(),
        });
    }
    if bio.height_cm < 100.0 || bio.height_cm > 250.0 {
        return Err(CoreError::InvalidInput {
            reason: "Chiều cao phải nằm trong khoảng 100 - 250 cm.".into(),
        });
    }
    if bio.weight_kg < 25.0 || bio.weight_kg > 300.0 {
        return Err(CoreError::InvalidInput {
            reason: "Cân nặng phải nằm trong khoảng 25 - 300 kg.".into(),
        });
    }

    // 1. BMR: Use Katch-McArdle if valid body fat % is provided, else Mifflin-St Jeor
    let bmr = match bio.body_fat_percent {
        Some(bf) if (4.0..=60.0).contains(&bf) => {
            let lean_body_mass_kg = bio.weight_kg * (1.0 - bf / 100.0);
            370.0 + (21.6 * lean_body_mass_kg)
        }
        _ => {
            let gender_offset = match bio.gender {
                Gender::Male => 5.0,
                Gender::Female => -161.0,
            };
            (10.0 * bio.weight_kg) + (6.25 * bio.height_cm) - (5.0 * bio.age as f64) + gender_offset
        }
    };

    // 2. TDEE
    let tdee = bmr * bio.activity_level.multiplier();

    // 3. Target Calories with clinical safety floor
    let safe_floor = match bio.gender {
        Gender::Male => 1500.0,
        Gender::Female => 1200.0,
    };

    let (raw_target, expected_weekly_change_kg) = match bio.goal {
        FitnessGoal::Cut => {
            // 18-20% deficit capped at 500 kcal/day (~0.45 kg/week sustainable fat loss)
            let deficit = (tdee * 0.18).clamp(300.0, 500.0);
            let target = (tdee - deficit).max(safe_floor);
            let actual_deficit = (tdee - target).max(0.0);
            (target, -(actual_deficit * 7.0) / 7700.0)
        }
        FitnessGoal::Maintain => (tdee, 0.0),
        FitnessGoal::LeanBulk => {
            let surplus = (tdee * 0.10).clamp(200.0, 320.0);
            (tdee + surplus, (surplus * 7.0) / 7700.0)
        }
        FitnessGoal::BodyRecomp => {
            // Very slight deficit (~100 kcal) with high protein
            let target = (tdee - 100.0).max(safe_floor);
            let actual_deficit = (tdee - target).max(0.0);
            (target, -(actual_deficit * 7.0) / 7700.0)
        }
    };

    let target_calories = raw_target.round() as u32;

    // 4. Macro Split based on evidence-based sports nutrition (ISSN)
    // Use reference weight (clamp overweight BMI so protein isn't absurdly high)
    let height_m = bio.height_cm / 100.0;
    let bmi = bio.weight_kg / (height_m * height_m);
    let reference_weight = if bmi > 28.0 {
        // Lean-adjusted reference weight for macro calculation
        (25.0 * height_m * height_m + bio.weight_kg) / 2.0
    } else {
        bio.weight_kg
    };

    let protein_per_kg = match bio.goal {
        FitnessGoal::Cut => 2.0,
        FitnessGoal::BodyRecomp => 2.1,
        FitnessGoal::LeanBulk => 1.8,
        FitnessGoal::Maintain => 1.6,
    };

    let protein_grams = (reference_weight * protein_per_kg).round() as u32;
    let protein_kcal = protein_grams as f64 * 4.0;

    // Fat: 25% of target calories (minimum 0.7 g/kg for hormonal health)
    let min_fat_g = (reference_weight * 0.7).round();
    let fat_grams = ((target_calories as f64 * 0.25) / 9.0)
        .max(min_fat_g)
        .round() as u32;
    let fat_kcal = fat_grams as f64 * 9.0;

    // Carbs: remaining calories (minimum 80g for brain & training fuel)
    let remaining_kcal = (target_calories as f64 - protein_kcal - fat_kcal).max(320.0);
    let carbs_grams = (remaining_kcal / 4.0).round() as u32;

    // Fiber: ~14g per 1000 kcal
    let fiber_grams = ((target_calories as f64 / 1000.0) * 14.0).round().clamp(20.0, 45.0) as u32;

    // Water: 35 ml/kg base + activity bonus
    let activity_water_bonus = match bio.activity_level {
        ActivityLevel::Sedentary => 0.0,
        ActivityLevel::Light => 250.0,
        ActivityLevel::Moderate => 450.0,
        ActivityLevel::Active => 650.0,
        ActivityLevel::VeryActive => 850.0,
    };
    let water_ml = (((bio.weight_kg * 35.0 + activity_water_bonus) / 50.0).round() * 50.0)
        .clamp(1500.0, 4500.0) as u32;

    let bmi_category = if bmi < 18.5 {
        "Thiếu cân (Underweight)"
    } else if bmi < 23.0 {
        "Bình thường (Normal - chuẩn Châu Á)"
    } else if bmi < 25.0 {
        "Thừa cân nhẹ (Overweight)"
    } else {
        "Béo phì (Obese)"
    }
    .to_string();

    Ok(DailyNutritionTargets {
        bmr: (bmr * 10.0).round() / 10.0,
        tdee: (tdee * 10.0).round() / 10.0,
        target_calories,
        protein_grams,
        carbs_grams,
        fat_grams,
        fiber_grams,
        water_ml,
        expected_weekly_change_kg: (expected_weekly_change_kg * 100.0).round() / 100.0,
        bmi: (bmi * 10.0).round() / 10.0,
        bmi_category,
    })
}

/// Adaptive TDEE check-in: compares 7-day rolling weight averages between last week
/// and this week against the user's goal, suggesting a gentle +-100..150 kcal nudge.
#[uniffi::export]
pub fn calculate_adaptive_tdee_adjustment(
    current_target_calories: u32,
    gender: Gender,
    goal: FitnessGoal,
    prev_week_avg_weight_kg: f64,
    curr_week_avg_weight_kg: f64,
    avg_daily_logged_calories: u32,
) -> Result<AdaptiveAdjustment, CoreError> {
    if prev_week_avg_weight_kg <= 20.0 || curr_week_avg_weight_kg <= 20.0 {
        return Err(CoreError::InvalidInput {
            reason: "Cân nặng trung bình tuần không hợp lệ.".into(),
        });
    }

    let actual_change = curr_week_avg_weight_kg - prev_week_avg_weight_kg;
    let rounded_change = (actual_change * 100.0).round() / 100.0;
    let safe_floor = match gender {
        Gender::Male => 1500i32,
        Gender::Female => 1200i32,
    };

    // Only suggest adjusting if user actually tracked within 15% of their target
    let adherence_diff =
        (avg_daily_logged_calories as i32 - current_target_calories as i32).abs();
    if adherence_diff > (current_target_calories as f64 * 0.20) as i32 {
        return Ok(AdaptiveAdjustment {
            suggested_delta_kcal: 0,
            new_target_calories: current_target_calories,
            actual_weekly_change_kg: rounded_change,
            explanation: "Lượng Calories ghi nhận tuần qua chênh lệch khá nhiều so với mục tiêu. Hãy duy trì tracking đều thêm 1 tuần trước khi điều chỉnh Target.".into(),
        });
    }

    let (delta, explanation) = match goal {
        FitnessGoal::Cut => {
            if actual_change > -0.15 {
                (
                    -120,
                    "Cân nặng tuần này giảm chậm (plateau). Đề xuất giảm nhẹ 120 kcal/ngày hoặc tăng thêm 2,000 bước đi bộ.".to_string(),
                )
            } else if actual_change < -0.9 {
                (
                    150,
                    "Cân nặng giảm hơi nhanh (>0.9 kg/tuần), dễ mất cơ. Đề xuất cộng thêm 150 kcal/ngày để giữ cơ tốt hơn.".to_string(),
                )
            } else {
                (
                    0,
                    "Tốc độ giảm mỡ đang rất lý tưởng (0.2 - 0.8 kg/tuần). Tiếp tục giữ nguyên mức Calories hiện tại!".to_string(),
                )
            }
        }
        FitnessGoal::LeanBulk => {
            if actual_change < 0.08 {
                (
                    130,
                    "Cân nặng chưa tăng đủ để tối ưu Lean Bulk. Đề xuất tăng thêm 130 kcal/ngày (ưu tiên Carbs quanh buổi tập).".to_string(),
                )
            } else if actual_change > 0.45 {
                (
                    -100,
                    "Cân nặng tăng hơi nhanh (>0.45 kg/tuần), có thể tích thêm mỡ. Đề xuất giảm nhẹ 100 kcal/ngày.".to_string(),
                )
            } else {
                (
                    0,
                    "Tốc độ tăng cơ sạch rất chuẩn. Tiếp tục duy trì chế độ hiện tại!".to_string(),
                )
            }
        }
        FitnessGoal::Maintain | FitnessGoal::BodyRecomp => {
            if actual_change > 0.35 {
                (
                    -100,
                    "Cân nặng có xu hướng nhích lên. Đề xuất giảm nhẹ 100 kcal/ngày để giữ ổn định.".to_string(),
                )
            } else if actual_change < -0.35 {
                (
                    100,
                    "Cân nặng giảm nhẹ hơn dự kiến. Đề xuất cộng thêm 100 kcal/ngày để đảm bảo hiệu suất tập luyện.".to_string(),
                )
            } else {
                (
                    0,
                    "Cân nặng ổn định rất tốt trong biên độ mục tiêu!".to_string(),
                )
            }
        }
    };

    let new_target = (current_target_calories as i32 + delta).max(safe_floor) as u32;
    let applied_delta = new_target as i32 - current_target_calories as i32;

    Ok(AdaptiveAdjustment {
        suggested_delta_kcal: applied_delta,
        new_target_calories: new_target,
        actual_weekly_change_kg: rounded_change,
        explanation,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_male_cut_mifflin_st_jeor() {
        let bio = UserBiometrics {
            age: 24,
            gender: Gender::Male,
            height_cm: 175.0,
            weight_kg: 75.0,
            target_weight_kg: 68.0,
            body_fat_percent: None,
            activity_level: ActivityLevel::Moderate,
            goal: FitnessGoal::Cut,
        };
        let res = calculate_daily_targets(bio).unwrap();
        // BMR = 10*75 + 6.25*175 - 5*24 + 5 = 750 + 1093.75 - 120 + 5 = 1728.75 -> 1728.8
        assert!((res.bmr - 1728.8).abs() < 0.2);
        // TDEE = 1728.75 * 1.55 = 2679.56
        assert!((res.tdee - 2679.6).abs() < 0.5);
        // 18% deficit = ~482 kcal -> target ~2197 kcal
        assert!(res.target_calories >= 2150 && res.target_calories <= 2250);
        // Protein = 2.0 * 75 = 150g
        assert_eq!(res.protein_grams, 150);
        assert!(res.water_ml >= 3000);
        assert!(res.expected_weekly_change_kg < -0.35);
    }

    #[test]
    fn test_female_safety_floor() {
        let bio = UserBiometrics {
            age: 28,
            gender: Gender::Female,
            height_cm: 152.0,
            weight_kg: 46.0,
            target_weight_kg: 44.0,
            body_fat_percent: None,
            activity_level: ActivityLevel::Sedentary,
            goal: FitnessGoal::Cut,
        };
        let res = calculate_daily_targets(bio).unwrap();
        assert!(res.target_calories >= 1200, "Must never drop below 1200 kcal safety floor");
    }

    #[test]
    fn test_katch_mcardle_when_body_fat_provided() {
        let bio = UserBiometrics {
            age: 25,
            gender: Gender::Male,
            height_cm: 175.0,
            weight_kg: 75.0,
            target_weight_kg: 80.0,
            body_fat_percent: Some(15.0),
            activity_level: ActivityLevel::Active,
            goal: FitnessGoal::LeanBulk,
        };
        let res = calculate_daily_targets(bio).unwrap();
        // LBM = 75 * 0.85 = 63.75; BMR = 370 + 21.6 * 63.75 = 1747.0
        assert!((res.bmr - 1747.0).abs() < 0.2);
        assert!(res.target_calories as f64 > res.tdee);
        assert!(res.expected_weekly_change_kg > 0.15);
    }

    #[test]
    fn test_adaptive_tdee_plateau() {
        let adj = calculate_adaptive_tdee_adjustment(
            2100,
            Gender::Male,
            FitnessGoal::Cut,
            74.0,
            73.95,
            2080,
        )
        .unwrap();
        assert_eq!(adj.suggested_delta_kcal, -120);
        assert_eq!(adj.new_target_calories, 1980);
    }

    #[test]
    fn test_invalid_biometrics_rejected() {
        let bio = UserBiometrics {
            age: 8,
            gender: Gender::Male,
            height_cm: 170.0,
            weight_kg: 60.0,
            target_weight_kg: 60.0,
            body_fat_percent: None,
            activity_level: ActivityLevel::Light,
            goal: FitnessGoal::Maintain,
        };
        assert!(calculate_daily_targets(bio).is_err());
    }
}
