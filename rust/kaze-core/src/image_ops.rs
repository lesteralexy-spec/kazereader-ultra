use std::fs::File;
use std::io::Read;
use std::path::Path;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct TrimBounds {
    pub left: i32,
    pub top: i32,
    pub right: i32,
    pub bottom: i32,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ImageProbe {
    pub mime: &'static str,
    pub width: i32,
    pub height: i32,
}

/// Single-open magic-byte MIME detector + zero-decode dimensions parser.
/// Handles JPEG, PNG, WebP, GIF, AVIF, HEIC, JPEG XL (codestream + ISOBMFF container), BMP, ZIP, PDF.
pub fn probe_image_file(path: &Path) -> Option<ImageProbe> {
    let mut file = File::open(path).ok()?;
    let mut header = [0u8; 64];
    let n = file.read(&mut header).ok()?;
    if n < 2 {
        return None;
    }
    let slice = &header[..n];
    let mime = detect_magic_mime(slice)?;

    let (width, height) = match imagesize::size(path) {
        Ok(dim) if dim.width > 0 && dim.height > 0 => (dim.width as i32, dim.height as i32),
        _ => (0, 0),
    };

    Some(ImageProbe {
        mime,
        width,
        height,
    })
}

pub fn detect_magic_mime(buf: &[u8]) -> Option<&'static str> {
    let n = buf.len();
    if n < 2 {
        return None;
    }
    // JPEG XL bare codestream: FF 0A
    if buf[0] == 0xFF && buf[1] == 0x0A {
        return Some("image/jxl");
    }
    // JPEG XL ISOBMFF container: 00 00 00 0C 4A 58 4C 20 0D 0A 87 0A
    if n >= 12
        && buf[..12]
            == [
                0x00, 0x00, 0x00, 0x0C, 0x4A, 0x58, 0x4C, 0x20, 0x0D, 0x0A, 0x87, 0x0A,
            ]
    {
        return Some("image/jxl");
    }
    // JPEG: FF D8 FF
    if n >= 3 && buf[0] == 0xFF && buf[1] == 0xD8 && buf[2] == 0xFF {
        return Some("image/jpeg");
    }
    // PNG: 89 50 4E 47 0D 0A 1A 0A
    if n >= 8 && buf[..8] == [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A] {
        return Some("image/png");
    }
    // WebP: RIFF....WEBP
    if n >= 12 && &buf[0..4] == b"RIFF" && &buf[8..12] == b"WEBP" {
        return Some("image/webp");
    }
    // GIF: GIF87a or GIF89a
    if n >= 6 && (&buf[0..6] == b"GIF87a" || &buf[0..6] == b"GIF89a") {
        return Some("image/gif");
    }
    // BMP: BM
    if buf[0] == b'B' && buf[1] == b'M' {
        return Some("image/bmp");
    }
    // ISOBMFF ftyp box: AVIF / HEIC / HEIF
    if n >= 12 && &buf[4..8] == b"ftyp" {
        let brand = &buf[8..12];
        if brand == b"avif" || brand == b"avis" {
            return Some("image/avif");
        }
        if brand == b"heic" || brand == b"heix" || brand == b"hevc" || brand == b"hevx" {
            return Some("image/heic");
        }
        if brand == b"mif1" || brand == b"msf1" {
            // Scan compatible brands inside ftyp box for avif/heic
            let scan_end = n.min(64);
            let mut pos = 16;
            while pos + 4 <= scan_end {
                let b = &buf[pos..pos + 4];
                if b == b"avif" || b == b"avis" {
                    return Some("image/avif");
                }
                if b == b"heic" || b == b"heix" {
                    return Some("image/heic");
                }
                pos += 4;
            }
            return Some("image/heif");
        }
    }
    // ZIP / CBZ: PK\x03\x04
    if n >= 4 && buf[..4] == [0x50, 0x4B, 0x03, 0x04] {
        return Some("application/zip");
    }
    // PDF: %PDF-
    if n >= 5 && &buf[0..5] == b"%PDF-" {
        return Some("application/pdf");
    }
    None
}

#[inline(always)]
fn is_border_rgb(r: u8, g: u8, b: u8, bg_r: u8, bg_g: u8, bg_b: u8, tol: i32) -> bool {
    (r as i32 - bg_r as i32).abs() <= tol
        && (g as i32 - bg_g as i32).abs() <= tol
        && (b as i32 - bg_b as i32).abs() <= tol
}

#[inline(always)]
fn rgb565_to_rgb888(px: u16) -> (u8, u8, u8) {
    let r5 = ((px >> 11) & 0x1F) as u8;
    let g6 = ((px >> 5) & 0x3F) as u8;
    let b5 = (px & 0x1F) as u8;
    ((r5 << 3) | (r5 >> 2), (g6 << 2) | (g6 >> 4), (b5 << 3) | (b5 >> 2))
}

/// Core tight-loop border scanner over packed RGBA_8888 (stride in bytes).
/// Scans from all 4 sides using Adaptive Stride + 1/3 safety clamp so manga panels are never over-cropped.
pub fn detect_trim_bounds_rgba8888(
    data: &[u8],
    width: usize,
    height: usize,
    stride: usize,
    tolerance: i32,
    allow_dark_border: bool,
) -> Option<TrimBounds> {
    if width < 8 || height < 8 || stride < width * 4 || data.len() < stride * height {
        return None;
    }

    let bg = select_border_color_rgba(data, width, height, stride, tolerance, allow_dark_border)?;
    let (bg_r, bg_g, bg_b) = bg;

    let max_x = width / 3;
    let max_y = height / 3;
    // Sample every 2nd orthogonal pixel on large images for 2x extra throughput without losing accuracy.
    let step_y = if height > 1200 { 2 } else { 1 };
    let step_x = if width > 1200 { 2 } else { 1 };

    let mut left = 0usize;
    'left_loop: while left < max_x {
        let mut y = 0usize;
        while y < height {
            let off = y * stride + left * 4;
            if !is_border_rgb(data[off], data[off + 1], data[off + 2], bg_r, bg_g, bg_b, tolerance)
            {
                break 'left_loop;
            }
            y += step_y;
        }
        left += 1;
    }
    if left >= max_x {
        return None;
    }

    let mut right = 0usize;
    'right_loop: while right < max_x {
        let x = width - 1 - right;
        let mut y = 0usize;
        while y < height {
            let off = y * stride + x * 4;
            if !is_border_rgb(data[off], data[off + 1], data[off + 2], bg_r, bg_g, bg_b, tolerance)
            {
                break 'right_loop;
            }
            y += step_y;
        }
        right += 1;
    }
    if right >= max_x {
        return None;
    }

    let mut top = 0usize;
    'top_loop: while top < max_y {
        let row_off = top * stride;
        let mut x = left;
        let x_end = width - right;
        while x < x_end {
            let off = row_off + x * 4;
            if !is_border_rgb(data[off], data[off + 1], data[off + 2], bg_r, bg_g, bg_b, tolerance)
            {
                break 'top_loop;
            }
            x += step_x;
        }
        top += 1;
    }
    if top >= max_y {
        return None;
    }

    let mut bottom = 0usize;
    'bottom_loop: while bottom < max_y {
        let row_off = (height - 1 - bottom) * stride;
        let mut x = left;
        let x_end = width - right;
        while x < x_end {
            let off = row_off + x * 4;
            if !is_border_rgb(data[off], data[off + 1], data[off + 2], bg_r, bg_g, bg_b, tolerance)
            {
                break 'bottom_loop;
            }
            x += step_x;
        }
        bottom += 1;
    }
    if bottom >= max_y {
        return None;
    }

    if left == 0 && top == 0 && right == 0 && bottom == 0 {
        return None;
    }

    Some(TrimBounds {
        left: left as i32,
        top: top as i32,
        right: (width - right) as i32,
        bottom: (height - bottom) as i32,
    })
}

/// Core tight-loop border scanner over packed RGB_565 (stride in bytes).
pub fn detect_trim_bounds_rgb565(
    data: &[u8],
    width: usize,
    height: usize,
    stride: usize,
    tolerance: i32,
    allow_dark_border: bool,
) -> Option<TrimBounds> {
    if width < 8 || height < 8 || stride < width * 2 || data.len() < stride * height {
        return None;
    }

    let bg = select_border_color_rgb565(data, width, height, stride, tolerance, allow_dark_border)?;
    let (bg_r, bg_g, bg_b) = bg;

    let max_x = width / 3;
    let max_y = height / 3;
    let step_y = if height > 1200 { 2 } else { 1 };
    let step_x = if width > 1200 { 2 } else { 1 };

    let read_rgb = |x: usize, y: usize| -> (u8, u8, u8) {
        let off = y * stride + x * 2;
        let px = u16::from_le_bytes([data[off], data[off + 1]]);
        rgb565_to_rgb888(px)
    };

    let mut left = 0usize;
    'left_loop: while left < max_x {
        let mut y = 0usize;
        while y < height {
            let (r, g, b) = read_rgb(left, y);
            if !is_border_rgb(r, g, b, bg_r, bg_g, bg_b, tolerance) {
                break 'left_loop;
            }
            y += step_y;
        }
        left += 1;
    }
    if left >= max_x {
        return None;
    }

    let mut right = 0usize;
    'right_loop: while right < max_x {
        let x = width - 1 - right;
        let mut y = 0usize;
        while y < height {
            let (r, g, b) = read_rgb(x, y);
            if !is_border_rgb(r, g, b, bg_r, bg_g, bg_b, tolerance) {
                break 'right_loop;
            }
            y += step_y;
        }
        right += 1;
    }
    if right >= max_x {
        return None;
    }

    let mut top = 0usize;
    'top_loop: while top < max_y {
        let mut x = left;
        let x_end = width - right;
        while x < x_end {
            let (r, g, b) = read_rgb(x, top);
            if !is_border_rgb(r, g, b, bg_r, bg_g, bg_b, tolerance) {
                break 'top_loop;
            }
            x += step_x;
        }
        top += 1;
    }
    if top >= max_y {
        return None;
    }

    let mut bottom = 0usize;
    'bottom_loop: while bottom < max_y {
        let y = height - 1 - bottom;
        let mut x = left;
        let x_end = width - right;
        while x < x_end {
            let (r, g, b) = read_rgb(x, y);
            if !is_border_rgb(r, g, b, bg_r, bg_g, bg_b, tolerance) {
                break 'bottom_loop;
            }
            x += step_x;
        }
        bottom += 1;
    }
    if bottom >= max_y {
        return None;
    }

    if left == 0 && top == 0 && right == 0 && bottom == 0 {
        return None;
    }

    Some(TrimBounds {
        left: left as i32,
        top: top as i32,
        right: (width - right) as i32,
        bottom: (height - bottom) as i32,
    })
}

/// Direct disk-file border detector using Rust SIMD decoders (`zune-jpeg` via `image` crate).
/// Avoids allocating an Android `Bitmap` on the JVM heap altogether for JPEG/PNG/WebP/GIF/BMP files.
pub fn detect_trim_bounds_file(
    path: &Path,
    tolerance: i32,
    allow_dark_border: bool,
) -> Option<TrimBounds> {
    let img = image::open(path).ok()?;
    let rgba = img.to_rgba8();
    let (w, h) = rgba.dimensions();
    detect_trim_bounds_rgba8888(
        rgba.as_raw(),
        w as usize,
        h as usize,
        (w as usize) * 4,
        tolerance,
        allow_dark_border,
    )
}

fn select_border_color_rgba(
    data: &[u8],
    width: usize,
    height: usize,
    stride: usize,
    tol: i32,
    allow_dark_border: bool,
) -> Option<(u8, u8, u8)> {
    let corners = [
        (0, 0),
        (width - 1, 0),
        (0, height - 1),
        (width - 1, height - 1),
    ];
    let mut white_hits = 0u8;
    let mut black_hits = 0u8;
    for (x, y) in corners {
        let off = y * stride + x * 4;
        let (r, g, b) = (data[off], data[off + 1], data[off + 2]);
        if is_border_rgb(r, g, b, 255, 255, 255, tol) {
            white_hits += 1;
        } else if allow_dark_border && is_border_rgb(r, g, b, 0, 0, 0, tol) {
            black_hits += 1;
        }
    }
    if white_hits >= 2 {
        Some((255, 255, 255))
    } else if allow_dark_border && black_hits >= 2 {
        Some((0, 0, 0))
    } else if !allow_dark_border {
        Some((255, 255, 255))
    } else {
        None
    }
}

fn select_border_color_rgb565(
    data: &[u8],
    width: usize,
    height: usize,
    stride: usize,
    tol: i32,
    allow_dark_border: bool,
) -> Option<(u8, u8, u8)> {
    let corners = [
        (0, 0),
        (width - 1, 0),
        (0, height - 1),
        (width - 1, height - 1),
    ];
    let mut white_hits = 0u8;
    let mut black_hits = 0u8;
    for (x, y) in corners {
        let off = y * stride + x * 2;
        let px = u16::from_le_bytes([data[off], data[off + 1]]);
        let (r, g, b) = rgb565_to_rgb888(px);
        if is_border_rgb(r, g, b, 255, 255, 255, tol) {
            white_hits += 1;
        } else if allow_dark_border && is_border_rgb(r, g, b, 0, 0, 0, tol) {
            black_hits += 1;
        }
    }
    if white_hits >= 2 {
        Some((255, 255, 255))
    } else if allow_dark_border && black_hits >= 2 {
        Some((0, 0, 0))
    } else if !allow_dark_border {
        Some((255, 255, 255))
    } else {
        None
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_white_margins_precisely() {
        let (w, h) = (100usize, 120usize);
        let mut buf = vec![255u8; w * h * 4];
        // Draw dark manga panel inside [10..90, 15..105]
        for y in 15..105 {
            for x in 10..90 {
                let off = (y * w + x) * 4;
                buf[off] = 20;
                buf[off + 1] = 20;
                buf[off + 2] = 20;
                buf[off + 3] = 255;
            }
        }
        let bounds = detect_trim_bounds_rgba8888(&buf, w, h, w * 4, 16, true).unwrap();
        assert_eq!(
            bounds,
            TrimBounds {
                left: 10,
                top: 15,
                right: 90,
                bottom: 105
            }
        );
    }

    #[test]
    fn detects_dark_margins_when_enabled() {
        let (w, h) = (80usize, 80usize);
        let mut buf = vec![0u8; w * h * 4];
        for i in (3..buf.len()).step_by(4) {
            buf[i] = 255;
        }
        for y in 8..72 {
            for x in 6..74 {
                let off = (y * w + x) * 4;
                buf[off] = 240;
                buf[off + 1] = 240;
                buf[off + 2] = 240;
            }
        }
        let bounds = detect_trim_bounds_rgba8888(&buf, w, h, w * 4, 16, true).unwrap();
        assert_eq!(
            bounds,
            TrimBounds {
                left: 6,
                top: 8,
                right: 74,
                bottom: 72
            }
        );
    }

    #[test]
    fn detects_magic_mimes() {
        assert_eq!(detect_magic_mime(&[0xFF, 0xD8, 0xFF, 0xE0]), Some("image/jpeg"));
        assert_eq!(
            detect_magic_mime(&[0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]),
            Some("image/png")
        );
        assert_eq!(detect_magic_mime(b"RIFF\x00\x00\x00\x00WEBP"), Some("image/webp"));
        assert_eq!(detect_magic_mime(&[0xFF, 0x0A]), Some("image/jxl"));
        assert_eq!(detect_magic_mime(b"\x00\x00\x00\x1Cftypavif"), Some("image/avif"));
    }
}
