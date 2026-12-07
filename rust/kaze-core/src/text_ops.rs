use std::cmp::Ordering;

/// Zero-allocation natural alphanumeric comparison (e.g. "ch2.jpg" < "ch10.jpg").
pub fn natural_cmp(a: &str, b: &str) -> Ordering {
    let ab = a.as_bytes();
    let bb = b.as_bytes();
    let mut ia = 0usize;
    let mut ib = 0usize;

    while ia < ab.len() && ib < bb.len() {
        let ca = ab[ia];
        let cb = bb[ib];

        if ca.is_ascii_digit() && cb.is_ascii_digit() {
            // Skip leading zeros for numeric magnitude comparison, keeping raw span for tiebreak
            let start_a = ia;
            let start_b = ib;
            while ia < ab.len() && ab[ia] == b'0' {
                ia += 1;
            }
            while ib < bb.len() && bb[ib] == b'0' {
                ib += 1;
            }
            let nz_a = ia;
            let nz_b = ib;
            while ia < ab.len() && ab[ia].is_ascii_digit() {
                ia += 1;
            }
            while ib < bb.len() && bb[ib].is_ascii_digit() {
                ib += 1;
            }
            let len_a = ia - nz_a;
            let len_b = ib - nz_b;
            match len_a.cmp(&len_b) {
                Ordering::Equal => {
                    match ab[nz_a..ia].cmp(&bb[nz_b..ib]) {
                        Ordering::Equal => {
                            // Prefer fewer leading zeros deterministically if numerically identical
                            let raw_cmp = (ia - start_a).cmp(&(ib - start_b));
                            if raw_cmp != Ordering::Equal {
                                return raw_cmp;
                            }
                        }
                        ord => return ord,
                    }
                }
                ord => return ord,
            }
        } else {
            // Compare non-digit characters directly (case-sensitive to match AlphanumComparator)
            let ord = ca.cmp(&cb);
            if ord != Ordering::Equal {
                return ord;
            }
            ia += 1;
            ib += 1;
        }
    }

    ab.len().cmp(&bb.len())
}

/// Returns permutation indices that sort `items` in natural alphanumeric order.
pub fn natural_sort_indices(items: &[String]) -> Vec<i32> {
    let mut indices: Vec<usize> = (0..items.len()).collect();
    indices.sort_by(|&i, &j| natural_cmp(&items[i], &items[j]));
    indices.into_iter().map(|i| i as i32).collect()
}

/// Two-row O(min(m, n)) Unicode Levenshtein distance using a reusable scratch buffer.
pub fn levenshtein_chars(a: &[char], b: &[char], prev: &mut Vec<usize>, curr: &mut Vec<usize>) -> usize {
    if a.is_empty() {
        return b.len();
    }
    if b.is_empty() {
        return a.len();
    }
    let (short, long) = if a.len() <= b.len() { (a, b) } else { (b, a) };
    let cols = short.len() + 1;
    prev.clear();
    prev.extend(0..cols);
    curr.resize(cols, 0);

    for (i, &lc) in long.iter().enumerate() {
        curr[0] = i + 1;
        for (j, &sc) in short.iter().enumerate() {
            let cost = usize::from(lc != sc);
            let del = prev[j + 1] + 1;
            let ins = curr[j] + 1;
            let sub = prev[j] + cost;
            curr[j + 1] = del.min(ins).min(sub);
        }
        std::mem::swap(prev, curr);
    }
    prev[short.len()]
}

/// Computes the best normalized Levenshtein similarity (0.0..=1.0) across all
/// `candidates × references` title pairs in a single native pass.
pub fn best_title_similarity(candidates: &[String], references: &[String]) -> f32 {
    if candidates.is_empty() || references.is_empty() {
        return 0.0;
    }

    let cand_chars: Vec<Vec<char>> = candidates
        .iter()
        .map(|s| s.trim().to_lowercase().chars().collect::<Vec<_>>())
        .filter(|v| !v.is_empty())
        .collect();

    let ref_chars: Vec<Vec<char>> = references
        .iter()
        .map(|s| s.trim().to_lowercase().chars().collect::<Vec<_>>())
        .filter(|v| !v.is_empty())
        .collect();

    if cand_chars.is_empty() || ref_chars.is_empty() {
        return 0.0;
    }

    let mut prev = Vec::with_capacity(64);
    let mut curr = Vec::with_capacity(64);
    let mut best = 0.0f32;

    for c in &cand_chars {
        for r in &ref_chars {
            if c == r {
                return 1.0;
            }
            let max_len = c.len().max(r.len());
            if max_len == 0 {
                return 1.0;
            }
            // Fast upper-bound prune: even with 0 substitutions, length diff bounds similarity
            let len_diff = c.len().abs_diff(r.len());
            let upper_bound = 1.0 - (len_diff as f32 / max_len as f32);
            if upper_bound <= best {
                continue;
            }
            let dist = levenshtein_chars(c, r, &mut prev, &mut curr);
            let sim = 1.0 - (dist as f32 / max_len as f32);
            if sim > best {
                best = sim;
            }
        }
    }
    best
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn natural_sorting_handles_chapter_numbers() {
        let mut pages = vec![
            "page_10.jpg".to_string(),
            "page_2.jpg".to_string(),
            "page_1.jpg".to_string(),
            "page_100.jpg".to_string(),
            "page_11.jpg".to_string(),
        ];
        pages.sort_by(|a, b| natural_cmp(a, b));
        assert_eq!(
            pages,
            vec![
                "page_1.jpg",
                "page_2.jpg",
                "page_10.jpg",
                "page_11.jpg",
                "page_100.jpg"
            ]
        );
    }

    #[test]
    fn title_similarity_finds_best_match() {
        let cands = vec!["Solo Leveling".to_string(), "Na Honjaman Level Up".to_string()];
        let refs = vec!["Solo Leveling: Ragnarok".to_string(), "Solo Leveling".to_string()];
        assert_eq!(best_title_similarity(&cands, &refs), 1.0);

        let near = best_title_similarity(
            &["One Piece".to_string()],
            &["One Peice".to_string()],
        );
        assert!(near > 0.75 && near < 1.0);
    }
}
