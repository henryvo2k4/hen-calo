use crate::error::CoreError;

#[derive(Debug, Clone, uniffi::Record)]
pub struct GpsPoint {
    pub latitude: f64,
    pub longitude: f64,
    pub altitude_m: f64,
    pub accuracy_m: f64,
    pub timestamp_ms: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct KmSplit {
    pub km_index: u32,
    pub duration_sec: u32,
    pub pace_sec_per_km: u32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct RunSummary {
    pub distance_km: f64,
    pub moving_duration_sec: u32,
    pub avg_pace_sec_per_km: u32,
    pub avg_speed_kmh: f64,
    pub elevation_gain_m: f64,
    pub calories_burned: u32,
    pub accepted_points: u32,
    pub splits: Vec<KmSplit>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum ActivityType {
    Running,
    Walking,
    Cycling,
    WeightTraining,
    Hiit,
    JumpRope,
    Swimming,
    Badminton,
    Yoga,
}

impl ActivityType {
    /// Standard MET values from the Compendium of Physical Activities.
    pub fn met_value(self) -> f64 {
        match self {
            ActivityType::Walking => 3.5,
            ActivityType::Yoga => 3.0,
            ActivityType::WeightTraining => 5.0,
            ActivityType::Badminton => 5.5,
            ActivityType::Cycling => 7.5,
            ActivityType::Swimming => 8.0,
            ActivityType::Hiit => 8.5,
            ActivityType::Running => 9.8,
            ActivityType::JumpRope => 11.0,
        }
    }
}

/// Haversine surface distance in meters between two WGS84 coordinates.
fn haversine_meters(lat1: f64, lon1: f64, lat2: f64, lon2: f64) -> f64 {
    const EARTH_RADIUS_M: f64 = 6_371_000.0;
    let d_lat = (lat2 - lat1).to_radians();
    let d_lon = (lon2 - lon1).to_radians();
    let a = (d_lat / 2.0).sin().powi(2)
        + lat1.to_radians().cos() * lat2.to_radians().cos() * (d_lon / 2.0).sin().powi(2);
    let c = 2.0 * a.sqrt().atan2((1.0 - a).sqrt());
    EARTH_RADIUS_M * c
}

/// Filters noisy GPS points, computes 3D distance, elevation gain, splits per km,
/// and calculates scientifically accurate running/walking calories using ACSM equations.
#[uniffi::export]
pub fn analyze_run_track(
    raw_points: Vec<GpsPoint>,
    user_weight_kg: f64,
) -> Result<RunSummary, CoreError> {
    if user_weight_kg < 25.0 || user_weight_kg > 300.0 {
        return Err(CoreError::InvalidInput {
            reason: "Cân nặng người dùng phải nằm trong khoảng 25 - 300 kg.".into(),
        });
    }

    // 1. Accuracy & spike filter
    const MAX_ACCURACY_M: f64 = 30.0;
    const MAX_HUMAN_SPEED_MPS: f64 = 11.5; // ~41.4 km/h (above elite sprint threshold -> GPS glitch)
    const MIN_STEP_DISTANCE_M: f64 = 1.5; // Ignore jitter while standing still

    let mut clean: Vec<GpsPoint> = Vec::with_capacity(raw_points.len());
    for pt in raw_points {
        if pt.accuracy_m > MAX_ACCURACY_M || pt.accuracy_m < 0.0 {
            continue;
        }
        if let Some(prev) = clean.last() {
            let dt_sec = (pt.timestamp_ms - prev.timestamp_ms) as f64 / 1000.0;
            if dt_sec <= 0.0 {
                continue;
            }
            let horiz_m = haversine_meters(prev.latitude, prev.longitude, pt.latitude, pt.longitude);
            let speed_mps = horiz_m / dt_sec;
            if speed_mps > MAX_HUMAN_SPEED_MPS {
                continue;
            }
            if horiz_m < MIN_STEP_DISTANCE_M && dt_sec < 10.0 {
                continue;
            }
        }
        clean.push(pt);
    }

    if clean.len() < 2 {
        return Ok(RunSummary {
            distance_km: 0.0,
            moving_duration_sec: 0,
            avg_pace_sec_per_km: 0,
            avg_speed_kmh: 0.0,
            elevation_gain_m: 0.0,
            calories_burned: 0,
            accepted_points: clean.len() as u32,
            splits: vec![],
        });
    }

    // 2. Accumulate distance, moving time, elevation gain, and km splits
    let mut total_distance_m = 0.0;
    let mut moving_time_sec = 0.0;
    let mut elevation_gain_m = 0.0;
    let mut splits: Vec<KmSplit> = Vec::new();
    let mut next_km_mark = 1000.0;
    let mut last_split_time_sec = 0.0;
    let mut km_index = 1u32;

    for pair in clean.windows(2) {
        let p1 = &pair[0];
        let p2 = &pair[1];
        let dt_sec = (p2.timestamp_ms - p1.timestamp_ms) as f64 / 1000.0;
        let horiz_m = haversine_meters(p1.latitude, p1.longitude, p2.latitude, p2.longitude);
        let d_alt = p2.altitude_m - p1.altitude_m;
        // Clamp altitude jump noise
        let clamped_d_alt = d_alt.clamp(-15.0, 15.0);
        if clamped_d_alt > 0.5 {
            elevation_gain_m += clamped_d_alt;
        }
        let dist_3d = (horiz_m * horiz_m + clamped_d_alt * clamped_d_alt).sqrt();

        // Pause detection: if gap > 30s with tiny movement, treat as paused
        if dt_sec > 30.0 && (dist_3d / dt_sec) < 0.4 {
            continue;
        }

        let prev_dist = total_distance_m;
        total_distance_m += dist_3d;
        moving_time_sec += dt_sec;

        while total_distance_m >= next_km_mark {
            let overshoot = total_distance_m - next_km_mark;
            let frac = if dist_3d > 0.0 {
                (next_km_mark - prev_dist).max(0.0) / dist_3d
            } else {
                1.0
            };
            let split_crossing_time = (moving_time_sec - dt_sec) + dt_sec * frac.clamp(0.0, 1.0);
            let split_dur = (split_crossing_time - last_split_time_sec).max(1.0).round() as u32;
            splits.push(KmSplit {
                km_index,
                duration_sec: split_dur,
                pace_sec_per_km: split_dur,
            });
            last_split_time_sec = split_crossing_time;
            km_index += 1;
            next_km_mark += 1000.0;
            let _ = overshoot;
        }
    }

    let distance_km = total_distance_m / 1000.0;
    let moving_duration_sec = moving_time_sec.round() as u32;
    let avg_speed_kmh = if moving_time_sec > 0.0 {
        distance_km / (moving_time_sec / 3600.0)
    } else {
        0.0
    };
    let avg_pace_sec_per_km = if distance_km > 0.01 {
        (moving_time_sec / distance_km).round() as u32
    } else {
        0
    };

    // 3. ACSM Running / Walking VO2 -> kcal calculation
    // Speed in meters/minute
    let speed_m_per_min = if moving_time_sec > 0.0 {
        total_distance_m / (moving_time_sec / 60.0)
    } else {
        0.0
    };
    let avg_grade = if total_distance_m > 10.0 {
        (elevation_gain_m / total_distance_m).clamp(0.0, 0.25)
    } else {
        0.0
    };

    let vo2_ml_per_kg_min = if avg_speed_kmh >= 7.0 {
        // ACSM Running equation: VO2 = 0.2 * speed + 0.9 * speed * grade + 3.5
        (0.2 * speed_m_per_min) + (0.9 * speed_m_per_min * avg_grade) + 3.5
    } else {
        // ACSM Walking equation: VO2 = 0.1 * speed + 1.8 * speed * grade + 3.5
        (0.1 * speed_m_per_min) + (1.8 * speed_m_per_min * avg_grade) + 3.5
    };

    // kcal/min = (VO2 * weight_kg) / 200.0 (approx 5 kcal per liter of O2)
    let duration_min = moving_time_sec / 60.0;
    let calories_burned = ((vo2_ml_per_kg_min * user_weight_kg / 200.0) * duration_min).round() as u32;

    Ok(RunSummary {
        distance_km: (distance_km * 100.0).round() / 100.0,
        moving_duration_sec,
        avg_pace_sec_per_km,
        avg_speed_kmh: (avg_speed_kmh * 10.0).round() / 10.0,
        elevation_gain_m: (elevation_gain_m * 10.0).round() / 10.0,
        calories_burned,
        accepted_points: clean.len() as u32,
        splits,
    })
}

/// Calculates calories burned for non-GPS workouts using standard MET formula:
/// kcal = MET * 3.5 * weight_kg / 200 * duration_minutes
#[uniffi::export]
pub fn calculate_activity_calories(
    activity: ActivityType,
    duration_minutes: u32,
    user_weight_kg: f64,
) -> Result<u32, CoreError> {
    if user_weight_kg < 25.0 || user_weight_kg > 300.0 {
        return Err(CoreError::InvalidInput {
            reason: "Cân nặng không hợp lệ.".into(),
        });
    }
    let met = activity.met_value();
    let kcal = (met * 3.5 * user_weight_kg / 200.0) * duration_minutes as f64;
    Ok(kcal.round() as u32)
}

/// Estimates active calories burned from daily hardware step counter.
#[uniffi::export]
pub fn estimate_step_calories(steps: u32, user_weight_kg: f64, height_cm: f64) -> u32 {
    if steps == 0 || user_weight_kg <= 0.0 || height_cm <= 0.0 {
        return 0;
    }
    // Average stride length ~ 0.414 * height
    let stride_m = (height_cm / 100.0) * 0.414;
    let distance_km = (steps as f64 * stride_m) / 1000.0;
    // Net walking energy cost ~ 0.55 kcal/kg/km
    (distance_km * user_weight_kg * 0.55).round() as u32
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_run_track_distance_and_gps_spike_filter() {
        // ~1.11 km north along longitude 106.7000 (Ho Chi Minh City) at 10 km/h (~6:00/km)
        // 0.01 deg latitude ~= 1111.95 m; at 10 km/h (2.778 m/s) takes ~400s
        let mut points = Vec::new();
        for i in 0..=40 {
            points.push(GpsPoint {
                latitude: 10.7700 + (i as f64) * 0.00025, // total +0.01 deg
                longitude: 106.7000,
                altitude_m: 10.0,
                accuracy_m: 8.0,
                timestamp_ms: i * 10_000, // every 10 seconds -> 400s total
            });
        }
        // Inject a bad GPS glitch point (10 km away in 1 second!)
        points.insert(
            15,
            GpsPoint {
                latitude: 10.9000,
                longitude: 106.7000,
                altitude_m: 10.0,
                accuracy_m: 5.0,
                timestamp_ms: 145_000,
            },
        );
        // Inject a low-accuracy point (accuracy 80m)
        points.insert(
            20,
            GpsPoint {
                latitude: 10.7750,
                longitude: 106.7100,
                altitude_m: 10.0,
                accuracy_m: 80.0,
                timestamp_ms: 195_000,
            },
        );

        let summary = analyze_run_track(points, 70.0).unwrap();
        assert!((summary.distance_km - 1.11).abs() < 0.05, "distance was {}", summary.distance_km);
        assert_eq!(summary.moving_duration_sec, 400);
        assert_eq!(summary.splits.len(), 1);
        assert!(summary.calories_burned >= 65 && summary.calories_burned <= 105, "kcal was {}", summary.calories_burned);
    }

    #[test]
    fn test_met_workout_calories() {
        // 30 min HIIT (MET 8.5) for 70 kg => 8.5 * 3.5 * 70 / 200 * 30 = 312.375
        let kcal = calculate_activity_calories(ActivityType::Hiit, 30, 70.0).unwrap();
        assert_eq!(kcal, 312);
    }

    #[test]
    fn test_step_calories() {
        // 10,000 steps for 70kg, 170cm -> ~7.04km -> ~271 kcal
        let kcal = estimate_step_calories(10_000, 70.0, 170.0);
        assert!(kcal >= 240 && kcal <= 310, "step kcal was {}", kcal);
    }
}
