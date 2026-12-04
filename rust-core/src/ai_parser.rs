use std::io::Cursor;

use image::codecs::jpeg::JpegEncoder;
use image::imageops::FilterType;
use serde::Deserialize;

use crate::error::CoreError;
use crate::nutrition::FitnessGoal;

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum ConfidenceLevel {
    High,
    Medium,
    Low,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct AnalyzedFoodItem {
    pub name: String,
    pub portion_description: String,
    pub estimated_grams: u32,
    pub calories: u32,
    pub protein_g: f64,
    pub carbs_g: f64,
    pub fat_g: f64,
    pub fiber_g: f64,
    pub confidence: ConfidenceLevel,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct AnalyzedMeal {
    pub meal_title: String,
    pub items: Vec<AnalyzedFoodItem>,
    pub total_calories: u32,
    pub total_protein_g: f64,
    pub total_carbs_g: f64,
    pub total_fat_g: f64,
    pub total_fiber_g: f64,
    pub coach_note: String,
    pub validation_warnings: Vec<String>,
}

/// Resizes and compresses a meal photo to JPEG in Rust before uploading to Vision AI.
/// Cuts typical 5MB smartphone photos down to ~120KB for sub-2s AI latency.
#[uniffi::export]
pub fn preprocess_meal_image(
    raw_bytes: Vec<u8>,
    max_dimension: u32,
    jpeg_quality: u8,
) -> Result<Vec<u8>, CoreError> {
    if raw_bytes.is_empty() {
        return Err(CoreError::ImageProcessing {
            reason: "Dữ liệu ảnh trống.".into(),
        });
    }
    let max_dim = max_dimension.clamp(256, 2048);
    let quality = jpeg_quality.clamp(40, 95);

    let img = image::load_from_memory(&raw_bytes).map_err(|e| CoreError::ImageProcessing {
        reason: format!("Không đọc được định dạng ảnh: {e}"),
    })?;

    let (w, h) = (img.width(), img.height());
    let resized = if w > max_dim || h > max_dim {
        img.resize(max_dim, max_dim, FilterType::Triangle)
    } else {
        img
    };

    let rgb = resized.to_rgb8();
    let mut out = Cursor::new(Vec::with_capacity(128 * 1024));
    let mut encoder = JpegEncoder::new_with_quality(&mut out, quality);
    encoder
        .encode(
            rgb.as_raw(),
            rgb.width(),
            rgb.height(),
            image::ExtendedColorType::Rgb8,
        )
        .map_err(|e| CoreError::ImageProcessing {
            reason: format!("Không nén được ảnh JPEG: {e}"),
        })?;

    Ok(out.into_inner())
}

/// Builds a compact, high-accuracy prompt for Gemini Vision to recognize Vietnamese
/// and international dishes and return strictly formatted JSON.
#[uniffi::export]
pub fn build_meal_analysis_prompt(goal: FitnessGoal, remaining_calories: i32) -> String {
    let goal_str = match goal {
        FitnessGoal::Cut => "Cut (giảm mỡ, ưu tiên giữ Protein cao)",
        FitnessGoal::Maintain => "Maintain (giữ cân ổn định)",
        FitnessGoal::LeanBulk => "Lean Bulk (tăng cơ sạch)",
        FitnessGoal::BodyRecomp => "Body Recomp (giảm mỡ tăng cơ đồng thời)",
    };

    format!(
        r#"Bạn là chuyên gia dinh dưỡng thể hình hiểu rất rõ ẩm thực Việt Nam và quốc tế.
Hãy phân tích hình ảnh bữa ăn này và nhận diện TỪNG món ăn tách biệt có trong khung hình (kể cả cơm, nước sốt/mỡ hành, trứng, rau, đồ uống nếu thấy rõ).

Ngữ cảnh người dùng:
- Mục tiêu hiện tại: {goal_str}
- Calories còn lại hôm nay trước bữa này: {remaining_calories} kcal

Yêu cầu QUAN TRỌNG:
1. Trả về DUY NHẤT một JSON object hợp lệ (không thêm markdown, không giải thích ngoài JSON).
2. Tên món ăn và lời khuyên dùng tiếng Việt tự nhiên, giữ nguyên các thuật ngữ dinh dưỡng tiếng Anh phổ biến như Calories, Protein, Carbs, Fat, Fiber, Macro.
3. Ước lượng khối lượng thực tế (estimated_grams) và tính Calories khớp với Macro (4*Protein + 4*Carbs + 9*Fat).
4. Nếu ảnh không phải đồ ăn hoặc quá mờ, trả về "items": [] và giải thích ngắn trong "coach_note".

Cấu trúc JSON bắt buộc:
{{
  "meal_title": "Tên ngắn gọn của bữa ăn (vd: Cơm tấm sườn trứng)",
  "items": [
    {{
      "name": "Tên từng món cụ thể",
      "portion_description": "Mô tả khẩu phần dễ hiểu (vd: 1 chén vừa, 1 miếng sườn)",
      "estimated_grams": 150,
      "calories": 210,
      "protein_g": 4.2,
      "carbs_g": 45.0,
      "fat_g": 0.5,
      "fiber_g": 0.6,
      "confidence": "high"
    }}
  ],
  "coach_note": "1-2 câu nhận xét ngắn gọn, thực tế dựa trên mục tiêu người dùng."
}}"#
    )
}

#[derive(Debug, Deserialize)]
struct RawAiMealResponse {
    meal_title: Option<String>,
    items: Option<Vec<RawAiFoodItem>>,
    coach_note: Option<String>,
}

#[derive(Debug, Deserialize)]
struct RawAiFoodItem {
    name: Option<String>,
    portion_description: Option<String>,
    estimated_grams: Option<f64>,
    calories: Option<f64>,
    protein_g: Option<f64>,
    carbs_g: Option<f64>,
    fat_g: Option<f64>,
    fiber_g: Option<f64>,
    confidence: Option<String>,
}

fn extract_json_object(raw: &str) -> &str {
    let trimmed = raw.trim();
    // Strip ```json ... ``` fences if present
    let without_fence = if let Some(rest) = trimmed.strip_prefix("```json") {
        rest.trim().strip_suffix("```").unwrap_or(rest).trim()
    } else if let Some(rest) = trimmed.strip_prefix("```") {
        rest.trim().strip_suffix("```").unwrap_or(rest).trim()
    } else {
        trimmed
    };

    if let (Some(start), Some(end)) = (without_fence.find('{'), without_fence.rfind('}')) {
        if end >= start {
            return &without_fence[start..=end];
        }
    }
    without_fence
}

fn round1(v: f64) -> f64 {
    (v.max(0.0) * 10.0).round() / 10.0
}

/// Parses raw AI JSON output and applies deterministic nutrition sanity checks in Rust:
/// - Rejects negative numbers and extreme AI hallucinations (>3000 kcal per dish)
/// - Reconciles declared calories against Atwater macro formula (4*P + 4*C + 9*F)
#[uniffi::export]
pub fn parse_and_validate_meal_json(raw_response: String) -> Result<AnalyzedMeal, CoreError> {
    let json_slice = extract_json_object(&raw_response);
    let parsed: RawAiMealResponse =
        serde_json::from_str(json_slice).map_err(|e| CoreError::AiParseError {
            reason: format!("Không parse được JSON từ AI: {e}"),
        })?;

    let mut warnings: Vec<String> = Vec::new();
    let mut items: Vec<AnalyzedFoodItem> = Vec::new();

    for raw_item in parsed.items.unwrap_or_default() {
        let name = raw_item
            .name
            .unwrap_or_else(|| "Món chưa rõ".into())
            .trim()
            .to_string();
        if name.is_empty() {
            continue;
        }

        let portion_description = raw_item
            .portion_description
            .unwrap_or_else(|| "1 phần".into())
            .trim()
            .to_string();

        let estimated_grams = raw_item.estimated_grams.unwrap_or(100.0).clamp(1.0, 2500.0).round() as u32;
        let protein_g = round1(raw_item.protein_g.unwrap_or(0.0).clamp(0.0, 300.0));
        let carbs_g = round1(raw_item.carbs_g.unwrap_or(0.0).clamp(0.0, 500.0));
        let fat_g = round1(raw_item.fat_g.unwrap_or(0.0).clamp(0.0, 250.0));
        let fiber_g = round1(raw_item.fiber_g.unwrap_or(0.0).clamp(0.0, 100.0));

        let macro_kcal = (protein_g * 4.0) + (carbs_g * 4.0) + (fat_g * 9.0);
        let raw_kcal = raw_item.calories.unwrap_or(0.0).max(0.0);

        let calories = if raw_kcal > 3000.0 {
            warnings.push(format!(
                "Món '{name}' có Calories bất thường ({raw_kcal:.0} kcal) -> đã tự tính lại theo Macro."
            ));
            macro_kcal.clamp(0.0, 3000.0).round() as u32
        } else if macro_kcal > 25.0 && (raw_kcal == 0.0 || ((raw_kcal - macro_kcal).abs() / macro_kcal) > 0.35) {
            warnings.push(format!(
                "Đã cân chỉnh Calories của '{name}' khớp với tỉ lệ Macro (4P + 4C + 9F)."
            ));
            macro_kcal.round() as u32
        } else {
            raw_kcal.round() as u32
        };

        let confidence = match raw_item
            .confidence
            .unwrap_or_else(|| "medium".into())
            .to_lowercase()
            .as_str()
        {
            "high" => ConfidenceLevel::High,
            "low" => ConfidenceLevel::Low,
            _ => ConfidenceLevel::Medium,
        };

        items.push(AnalyzedFoodItem {
            name,
            portion_description,
            estimated_grams,
            calories,
            protein_g,
            carbs_g,
            fat_g,
            fiber_g,
            confidence,
        });
    }

    let total_calories: u32 = items.iter().map(|i| i.calories).sum();
    let total_protein_g = round1(items.iter().map(|i| i.protein_g).sum());
    let total_carbs_g = round1(items.iter().map(|i| i.carbs_g).sum());
    let total_fat_g = round1(items.iter().map(|i| i.fat_g).sum());
    let total_fiber_g = round1(items.iter().map(|i| i.fiber_g).sum());

    let meal_title = parsed
        .meal_title
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(|| {
            if items.is_empty() {
                "Chưa nhận diện được món ăn".into()
            } else {
                items[0].name.clone()
            }
        });

    let coach_note = parsed
        .coach_note
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(|| "Hãy kiểm tra lại khẩu phần (gram) trước khi lưu để đảm bảo độ chính xác nhé!".into());

    Ok(AnalyzedMeal {
        meal_title,
        items,
        total_calories,
        total_protein_g,
        total_carbs_g,
        total_fat_g,
        total_fiber_g,
        coach_note,
        validation_warnings: warnings,
    })
}

/// Scales a food item proportionally when the user drags the portion slider (e.g. 0.5x to 2.0x).
#[uniffi::export]
pub fn scale_food_item(item: AnalyzedFoodItem, multiplier: f64) -> AnalyzedFoodItem {
    let m = multiplier.clamp(0.1, 5.0);
    AnalyzedFoodItem {
        name: item.name,
        portion_description: item.portion_description,
        estimated_grams: ((item.estimated_grams as f64) * m).round().max(1.0) as u32,
        calories: ((item.calories as f64) * m).round() as u32,
        protein_g: round1(item.protein_g * m),
        carbs_g: round1(item.carbs_g * m),
        fat_g: round1(item.fat_g * m),
        fiber_g: round1(item.fiber_g * m),
        confidence: item.confidence,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use image::{ImageBuffer, Rgb};

    #[test]
    fn test_preprocess_meal_image_resizes_large_image() {
        // Generate an in-memory 1600x1200 PNG image
        let img = ImageBuffer::from_fn(1600, 1200, |x, y| {
            Rgb([(x % 256) as u8, (y % 256) as u8, 128u8])
        });
        let mut png_bytes = Cursor::new(Vec::new());
        img.write_to(&mut png_bytes, image::ImageFormat::Png).unwrap();

        let compressed = preprocess_meal_image(png_bytes.into_inner(), 1024, 80).unwrap();
        let decoded = image::load_from_memory(&compressed).unwrap();
        assert_eq!(decoded.width(), 1024);
        assert_eq!(decoded.height(), 768);
        assert!(compressed.len() < 200_000);
    }

    #[test]
    fn test_parse_fenced_json_and_reconcile_outlier() {
        let raw = r#"```json
        {
          "meal_title": "Cơm tấm sườn trứng",
          "items": [
            {
              "name": "Cơm tấm",
              "portion_description": "1 đĩa vừa",
              "estimated_grams": 180,
              "calories": 240,
              "protein_g": 4.5,
              "carbs_g": 52.0,
              "fat_g": 0.6,
              "fiber_g": 0.8,
              "confidence": "high"
            },
            {
              "name": "Sườn nướng",
              "portion_description": "1 miếng",
              "estimated_grams": 120,
              "calories": 99999,
              "protein_g": 26.0,
              "carbs_g": 6.0,
              "fat_g": 14.0,
              "fiber_g": 0.0,
              "confidence": "medium"
            }
          ],
          "coach_note": "Bữa ăn đủ Protein, có thể thêm rau xanh để tăng Fiber."
        }
        ```"#;

        let meal = parse_and_validate_meal_json(raw.into()).unwrap();
        assert_eq!(meal.items.len(), 2);
        // Sườn nướng hallucinated 99999 -> reconciled to 26*4 + 6*4 + 14*9 = 104 + 24 + 126 = 254
        assert_eq!(meal.items[1].calories, 254);
        assert_eq!(meal.total_calories, 240 + 254);
        assert_eq!(meal.validation_warnings.len(), 1);
    }

    #[test]
    fn test_scale_food_item() {
        let base = AnalyzedFoodItem {
            name: "Phở bò tái".into(),
            portion_description: "1 tô vừa".into(),
            estimated_grams: 450,
            calories: 460,
            protein_g: 28.0,
            carbs_g: 56.0,
            fat_g: 12.0,
            fiber_g: 2.0,
            confidence: ConfidenceLevel::High,
        };
        let half = scale_food_item(base, 0.5);
        assert_eq!(half.calories, 230);
        assert_eq!(half.protein_g, 14.0);
        assert_eq!(half.estimated_grams, 225);
    }
}
