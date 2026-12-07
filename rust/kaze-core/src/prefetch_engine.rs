// Rolling-chunk priority planner adapted from https://github.com/mihonapp/mihon (HttpPageLoader)
// Copyright Mihon Open Source Project, Apache-2.0

use once_cell::sync::Lazy;
use parking_lot::RwLock;
use std::collections::HashMap;
use std::time::{SystemTime, UNIX_EPOCH};

/// Plans a rolling-chunk prefetch order around `selected_index` and packs the result
/// into a flat `Vec<i64>` for zero-overhead JNI transfer:
/// `[chunk_count, chunk0_len, id..., chunk1_len, id..., window_count, window_id...]`
pub fn plan_rolling_prefetch_packed(
    item_ids: &[i64],
    selected_index: usize,
    ahead_count: usize,
    behind_count: usize,
    start_chunk_size: usize,
    max_chunk_size: usize,
    include_selected: bool,
) -> Vec<i64> {
    let n = item_ids.len();
    if n == 0 || selected_index >= n || start_chunk_size == 0 || max_chunk_size < start_chunk_size {
        return vec![0, 0];
    }

    let min_idx = selected_index.saturating_sub(behind_count);
    let max_idx = selected_index.saturating_add(ahead_count).min(n - 1);
    let cap = max_idx - min_idx + 1;

    let mut ordered = Vec::with_capacity(cap);
    let mut window = Vec::with_capacity(cap);

    window.push(item_ids[selected_index]);
    if include_selected {
        ordered.push(item_ids[selected_index]);
    }
    if selected_index + 1 <= max_idx {
        let id = item_ids[selected_index + 1];
        ordered.push(id);
        window.push(id);
    }
    if selected_index > min_idx {
        let id = item_ids[selected_index - 1];
        ordered.push(id);
        window.push(id);
    }
    if selected_index + 2 <= max_idx {
        for &id in &item_ids[(selected_index + 2)..=max_idx] {
            ordered.push(id);
            window.push(id);
        }
    }
    if selected_index >= min_idx + 2 {
        for i in (min_idx..=(selected_index - 2)).rev() {
            let id = item_ids[i];
            ordered.push(id);
            window.push(id);
        }
    }

    // Build rolling chunks: start_chunk_size, +1, ..., capped at max_chunk_size
    let mut chunks: Vec<&[i64]> = Vec::new();
    let mut chunk_size = start_chunk_size;
    let mut cursor = 0usize;
    while cursor < ordered.len() {
        let take = chunk_size.min(ordered.len() - cursor);
        chunks.push(&ordered[cursor..cursor + take]);
        cursor += take;
        if chunk_size < max_chunk_size {
            chunk_size += 1;
        }
    }

    let mut out = Vec::with_capacity(2 + chunks.len() + ordered.len() + window.len());
    out.push(chunks.len() as i64);
    for chunk in chunks {
        out.push(chunk.len() as i64);
        out.extend_from_slice(chunk);
    }
    out.push(window.len() as i64);
    out.extend_from_slice(&window);
    out
}

// ---------------------------------------------------------------------------
// Native Adaptive EMA Source Speed Tracker & Soft Circuit Breaker
// ---------------------------------------------------------------------------

const EMA_ALPHA: f64 = 0.35;
const DEFAULT_UNKNOWN_LATENCY_MS: f64 = 1_500.0;
const FAILURE_LATENCY_FLOOR_MS: i64 = 6_000;
const MAX_TRACKED_LATENCY_MS: i64 = 20_000;
const FAILURE_PENALTY_MS: f64 = 10_000.0;
const MAX_FAILURE_STREAK: u32 = 5;
const CIRCUIT_BREAKER_THRESHOLD: u32 = 3;
const FAILURE_COOLDOWN_MS: u64 = 3 * 60 * 1_000;

#[derive(Debug, Clone, Copy)]
pub struct SourceStats {
    pub ema_latency_ms: f64,
    pub consecutive_failures: u32,
    pub last_failure_at_ms: u64,
    pub success_count: u32,
}

static SPEED_TABLE: Lazy<RwLock<HashMap<String, SourceStats>>> =
    Lazy::new(|| RwLock::new(HashMap::with_capacity(128)));

fn now_millis() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as u64)
        .unwrap_or(0)
}

pub fn speed_record_success(source_name: &str, duration_ms: i64) {
    let clamped = duration_ms.clamp(1, MAX_TRACKED_LATENCY_MS) as f64;
    let mut map = SPEED_TABLE.write();
    map.entry(source_name.to_string())
        .and_modify(|s| {
            s.ema_latency_ms = s.ema_latency_ms * (1.0 - EMA_ALPHA) + clamped * EMA_ALPHA;
            s.consecutive_failures = 0;
            s.success_count = s.success_count.saturating_add(1);
        })
        .or_insert(SourceStats {
            ema_latency_ms: clamped,
            consecutive_failures: 0,
            last_failure_at_ms: 0,
            success_count: 1,
        });
}

pub fn speed_record_failure(source_name: &str, duration_ms: i64) {
    let now = now_millis();
    let penalized = duration_ms
        .max(FAILURE_LATENCY_FLOOR_MS)
        .min(MAX_TRACKED_LATENCY_MS) as f64;
    let mut map = SPEED_TABLE.write();
    map.entry(source_name.to_string())
        .and_modify(|s| {
            s.ema_latency_ms = s.ema_latency_ms * (1.0 - EMA_ALPHA) + penalized * EMA_ALPHA;
            s.consecutive_failures = (s.consecutive_failures + 1).min(MAX_FAILURE_STREAK);
            s.last_failure_at_ms = now;
        })
        .or_insert(SourceStats {
            ema_latency_ms: penalized,
            consecutive_failures: 1,
            last_failure_at_ms: now,
            success_count: 0,
        });
}

fn score_for(stats: Option<&SourceStats>, now: u64) -> (bool, f64) {
    let Some(s) = stats else {
        return (false, DEFAULT_UNKNOWN_LATENCY_MS);
    };
    let in_cooldown =
        s.consecutive_failures > 0 && now.saturating_sub(s.last_failure_at_ms) < FAILURE_COOLDOWN_MS;
    let deprioritized = s.consecutive_failures >= CIRCUIT_BREAKER_THRESHOLD && in_cooldown;
    let penalty = if in_cooldown {
        (s.consecutive_failures as f64) * FAILURE_PENALTY_MS
    } else {
        0.0
    };
    (deprioritized, s.ema_latency_ms + penalty)
}

pub fn speed_priority_score(source_name: &str) -> f64 {
    let now = now_millis();
    let map = SPEED_TABLE.read();
    score_for(map.get(source_name), now).1
}

pub fn speed_is_deprioritized(source_name: &str) -> bool {
    let now = now_millis();
    let map = SPEED_TABLE.read();
    score_for(map.get(source_name), now).0
}

pub fn speed_clear() {
    SPEED_TABLE.write().clear();
}

/// Ranks an entire batch of sources (e.g., 1,200+ built-in & Mihon sources) in a single lock acquisition.
/// Ordering: non-deprioritized first -> higher `base_priorities` first -> lower latency score first.
pub fn speed_rank_indices(source_names: &[String], base_priorities: &[i32]) -> Vec<i32> {
    let n = source_names.len();
    let now = now_millis();
    let map = SPEED_TABLE.read();

    let mut keys: Vec<(usize, bool, i32, f64)> = Vec::with_capacity(n);
    for i in 0..n {
        let (deprioritized, score) = score_for(map.get(&source_names[i]), now);
        let prio = base_priorities.get(i).copied().unwrap_or(0);
        keys.push((i, deprioritized, prio, score));
    }
    drop(map);

    keys.sort_by(|a, b| {
        a.1.cmp(&b.1)
            .then_with(|| b.2.cmp(&a.2))
            .then_with(|| a.3.total_cmp(&b.3))
            .then_with(|| a.0.cmp(&b.0))
    });

    keys.into_iter().map(|k| k.0 as i32).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rolling_prefetch_matches_priority_and_chunk_sizes() {
        let ids: Vec<i64> = (0..20).collect();
        let packed = plan_rolling_prefetch_packed(&ids, 5, 8, 2, 1, 4, false);
        assert_eq!(packed[0], 4); // 4 chunks: sizes 1, 2, 3, 4
        let mut idx = 1usize;
        let mut chunks = Vec::new();
        for _ in 0..packed[0] {
            let len = packed[idx] as usize;
            idx += 1;
            chunks.push(packed[idx..idx + len].to_vec());
            idx += len;
        }
        assert_eq!(chunks[0], vec![6]);
        assert_eq!(chunks[1], vec![4, 7]);
        assert_eq!(chunks[2], vec![8, 9, 10]);
        assert_eq!(chunks[3], vec![11, 12, 13, 3]);
        let win_len = packed[idx] as usize;
        assert_eq!(win_len, 11);
    }

    #[test]
    fn speed_rank_puts_fast_sources_first_and_circuit_broken_last() {
        speed_clear();
        speed_record_success("FAST_A", 120);
        speed_record_success("SLOW_B", 4500);
        for _ in 0..3 {
            speed_record_failure("DEAD_C", 12000);
        }
        let names = vec![
            "DEAD_C".to_string(),
            "SLOW_B".to_string(),
            "FAST_A".to_string(),
        ];
        let ranked = speed_rank_indices(&names, &[0, 0, 0]);
        assert_eq!(ranked, vec![2, 1, 0]);
    }
}
