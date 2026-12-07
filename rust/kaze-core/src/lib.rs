mod android_bitmap;
pub mod hash_ops;
pub mod http_fastpath;
pub mod image_ops;
pub mod prefetch_engine;
pub mod text_ops;
pub mod zip_index;

use jni::objects::{JByteArray, JClass, JIntArray, JLongArray, JObject, JObjectArray, JString};
use jni::sys::{jboolean, jdouble, jfloat, jint, jlong, jobject, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::Path;

const ENGINE_VERSION: &str = "kaze-core/1.0.0-rust-jni";

fn jstring_to_rust(env: &mut JNIEnv, s: &JString) -> Option<String> {
    if s.is_null() {
        return None;
    }
    env.get_string(s).ok().map(Into::into)
}

fn read_string_array(env: &mut JNIEnv, arr: &JObjectArray) -> Vec<String> {
    if arr.is_null() {
        return Vec::new();
    }
    let len = env.get_array_length(arr).unwrap_or(0).max(0) as usize;
    let mut out = Vec::with_capacity(len);
    for i in 0..len {
        let obj = match env.get_object_array_element(arr, i as i32) {
            Ok(o) => o,
            Err(_) => {
                out.push(String::new());
                continue;
            }
        };
        let jstr = JString::from(obj);
        let s = jstring_to_rust(env, &jstr).unwrap_or_default();
        out.push(s);
    }
    out
}

fn new_jstring_or_null(env: &mut JNIEnv, value: Option<String>) -> jstring {
    match value {
        Some(s) => env
            .new_string(s)
            .map(|js| js.into_raw())
            .unwrap_or(std::ptr::null_mut()),
        None => std::ptr::null_mut(),
    }
}

fn bounds_to_jintarray(env: &mut JNIEnv, bounds: Option<image_ops::TrimBounds>) -> jobject {
    let Some(b) = bounds else {
        return std::ptr::null_mut();
    };
    let arr = match env.new_int_array(4) {
        Ok(a) => a,
        Err(_) => return std::ptr::null_mut(),
    };
    let vals = [b.left, b.top, b.right, b.bottom];
    if env.set_int_array_region(&arr, 0, &vals).is_err() {
        return std::ptr::null_mut();
    }
    arr.into_raw()
}

// ============================================================================
// JNI Exports for io.github.landwarderer.futon.core.rust.KazeNativeCore
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_engineVersion(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        new_jstring_or_null(&mut env, Some(ENGINE_VERSION.to_string()))
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_detectTrimBoundsFile(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
    tolerance: jint,
    allow_dark_border: jboolean,
) -> jobject {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(p) = jstring_to_rust(&mut env, &path) else {
            return std::ptr::null_mut();
        };
        let bounds =
            image_ops::detect_trim_bounds_file(Path::new(&p), tolerance, allow_dark_border != 0);
        bounds_to_jintarray(&mut env, bounds)
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
#[allow(unused_mut)]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_detectTrimBoundsBitmap(
    mut env: JNIEnv,
    _class: JClass,
    bitmap: JObject,
    tolerance: jint,
    allow_dark_border: jboolean,
) -> jobject {
    #[cfg(target_os = "android")]
    {
        catch_unwind(AssertUnwindSafe(|| {
            let raw_env = env.get_native_interface();
            let raw_bmp = bitmap.as_raw();
            let bounds = unsafe {
                let Some(locked) = android_bitmap::imp::LockedBitmap::lock(raw_env, raw_bmp) else {
                    return std::ptr::null_mut();
                };
                let w = locked.info.width as usize;
                let h = locked.info.height as usize;
                let stride = locked.info.stride as usize;
                let allow_dark = allow_dark_border != 0;
                match locked.info.format {
                    android_bitmap::imp::ANDROID_BITMAP_FORMAT_RGBA_8888 => {
                        image_ops::detect_trim_bounds_rgba8888(
                            locked.bytes(),
                            w,
                            h,
                            stride,
                            tolerance,
                            allow_dark,
                        )
                    }
                    android_bitmap::imp::ANDROID_BITMAP_FORMAT_RGB_565 => {
                        image_ops::detect_trim_bounds_rgb565(
                            locked.bytes(),
                            w,
                            h,
                            stride,
                            tolerance,
                            allow_dark,
                        )
                    }
                    _ => None,
                }
            };
            bounds_to_jintarray(&mut env, bounds)
        }))
        .unwrap_or(std::ptr::null_mut())
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (env, bitmap, tolerance, allow_dark_border);
        std::ptr::null_mut()
    }
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_probeImageFile(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(p) = jstring_to_rust(&mut env, &path) else {
            return std::ptr::null_mut();
        };
        let encoded = image_ops::probe_image_file(Path::new(&p))
            .map(|probe| format!("{}|{}|{}", probe.mime, probe.width, probe.height));
        new_jstring_or_null(&mut env, encoded)
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_zipEntrySize(
    mut env: JNIEnv,
    _class: JClass,
    zip_path: JString,
    entry_name: JString,
) -> jlong {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(zp) = jstring_to_rust(&mut env, &zip_path) else {
            return -1;
        };
        let Some(en) = jstring_to_rust(&mut env, &entry_name) else {
            return -1;
        };
        zip_index::zip_entry_size(Path::new(&zp), &en)
    }))
    .unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_zipListImagesSorted(
    mut env: JNIEnv,
    _class: JClass,
    zip_path: JString,
) -> jobject {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(zp) = jstring_to_rust(&mut env, &zip_path) else {
            return std::ptr::null_mut();
        };
        let Some(list) = zip_index::zip_list_images_sorted(Path::new(&zp)) else {
            return std::ptr::null_mut();
        };
        let string_cls = match env.find_class("java/lang/String") {
            Ok(c) => c,
            Err(_) => return std::ptr::null_mut(),
        };
        let arr = match env.new_object_array(list.len() as i32, string_cls, JObject::null()) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        for (i, item) in list.iter().enumerate() {
            if let Ok(js) = env.new_string(item) {
                let _ = env.set_object_array_element(&arr, i as i32, js);
            }
        }
        arr.into_raw()
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_zipExtractEntry(
    mut env: JNIEnv,
    _class: JClass,
    zip_path: JString,
    entry_name: JString,
) -> jobject {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(zp) = jstring_to_rust(&mut env, &zip_path) else {
            return std::ptr::null_mut();
        };
        let Some(en) = jstring_to_rust(&mut env, &entry_name) else {
            return std::ptr::null_mut();
        };
        let Some(bytes) = zip_index::zip_extract_entry(Path::new(&zp), &en) else {
            return std::ptr::null_mut();
        };
        env.byte_array_from_slice(&bytes)
            .map(|a| a.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_naturalSortIndices(
    mut env: JNIEnv,
    _class: JClass,
    items: JObjectArray,
) -> jobject {
    catch_unwind(AssertUnwindSafe(|| {
        let strings = read_string_array(&mut env, &items);
        let indices = text_ops::natural_sort_indices(&strings);
        let arr = match env.new_int_array(indices.len() as i32) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        if env.set_int_array_region(&arr, 0, &indices).is_err() {
            return std::ptr::null_mut();
        }
        arr.into_raw()
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_bestTitleSimilarity(
    mut env: JNIEnv,
    _class: JClass,
    candidates: JObjectArray,
    references: JObjectArray,
) -> jfloat {
    catch_unwind(AssertUnwindSafe(|| {
        let cands = read_string_array(&mut env, &candidates);
        let refs = read_string_array(&mut env, &references);
        text_ops::best_title_similarity(&cands, &refs)
    }))
    .unwrap_or(0.0)
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_blake3Bytes(
    mut env: JNIEnv,
    _class: JClass,
    data: JByteArray,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let bytes = match env.convert_byte_array(&data) {
            Ok(b) => b,
            Err(_) => return std::ptr::null_mut(),
        };
        let hex = hash_ops::blake3_hex_bytes(&bytes);
        new_jstring_or_null(&mut env, Some(hex))
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_blake3File(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(p) = jstring_to_rust(&mut env, &path) else {
            return std::ptr::null_mut();
        };
        let hex = hash_ops::blake3_hex_file(Path::new(&p));
        new_jstring_or_null(&mut env, hex)
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_planRollingPrefetch(
    env: JNIEnv,
    _class: JClass,
    item_ids: JLongArray,
    selected_index: jint,
    ahead_count: jint,
    behind_count: jint,
    start_chunk_size: jint,
    max_chunk_size: jint,
    include_selected: jboolean,
) -> jobject {
    catch_unwind(AssertUnwindSafe(|| {
        if item_ids.is_null() || selected_index < 0 {
            return std::ptr::null_mut();
        }
        let len = env.get_array_length(&item_ids).unwrap_or(0).max(0) as usize;
        let mut ids = vec![0i64; len];
        if env.get_long_array_region(&item_ids, 0, &mut ids).is_err() {
            return std::ptr::null_mut();
        }
        let packed = prefetch_engine::plan_rolling_prefetch_packed(
            &ids,
            selected_index as usize,
            ahead_count.max(0) as usize,
            behind_count.max(0) as usize,
            start_chunk_size.max(1) as usize,
            max_chunk_size.max(start_chunk_size.max(1)) as usize,
            include_selected != 0,
        );
        let out = match env.new_long_array(packed.len() as i32) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        if env.set_long_array_region(&out, 0, &packed).is_err() {
            return std::ptr::null_mut();
        }
        out.into_raw()
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_speedRecordSuccess(
    mut env: JNIEnv,
    _class: JClass,
    source_name: JString,
    duration_ms: jlong,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        if let Some(name) = jstring_to_rust(&mut env, &source_name) {
            prefetch_engine::speed_record_success(&name, duration_ms);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_speedRecordFailure(
    mut env: JNIEnv,
    _class: JClass,
    source_name: JString,
    duration_ms: jlong,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        if let Some(name) = jstring_to_rust(&mut env, &source_name) {
            prefetch_engine::speed_record_failure(&name, duration_ms);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_speedPriorityScore(
    mut env: JNIEnv,
    _class: JClass,
    source_name: JString,
) -> jdouble {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(name) = jstring_to_rust(&mut env, &source_name) else {
            return 1_500.0;
        };
        prefetch_engine::speed_priority_score(&name)
    }))
    .unwrap_or(1_500.0)
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_speedIsDeprioritized(
    mut env: JNIEnv,
    _class: JClass,
    source_name: JString,
) -> jboolean {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(name) = jstring_to_rust(&mut env, &source_name) else {
            return JNI_FALSE;
        };
        if prefetch_engine::speed_is_deprioritized(&name) {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    }))
    .unwrap_or(JNI_FALSE)
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_speedRankIndices(
    mut env: JNIEnv,
    _class: JClass,
    source_names: JObjectArray,
    base_priorities: JIntArray,
) -> jobject {
    catch_unwind(AssertUnwindSafe(|| {
        let names = read_string_array(&mut env, &source_names);
        let p_len = if base_priorities.is_null() {
            0
        } else {
            env.get_array_length(&base_priorities).unwrap_or(0).max(0) as usize
        };
        let mut prios = vec![0i32; p_len];
        if p_len > 0 {
            let _ = env.get_int_array_region(&base_priorities, 0, &mut prios);
        }
        let ranked = prefetch_engine::speed_rank_indices(&names, &prios);
        let arr = match env.new_int_array(ranked.len() as i32) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        if env.set_int_array_region(&arr, 0, &ranked).is_err() {
            return std::ptr::null_mut();
        }
        arr.into_raw()
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_speedClear(
    _env: JNIEnv,
    _class: JClass,
) {
    let _ = catch_unwind(AssertUnwindSafe(prefetch_engine::speed_clear));
}

#[no_mangle]
pub extern "system" fn Java_io_github_landwarderer_futon_core_rust_KazeNativeCore_httpFetchToFile(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
    header_names: JObjectArray,
    header_values: JObjectArray,
    dest_path: JString,
    timeout_ms: jlong,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(u) = jstring_to_rust(&mut env, &url) else {
            return std::ptr::null_mut();
        };
        let Some(dp) = jstring_to_rust(&mut env, &dest_path) else {
            return std::ptr::null_mut();
        };
        let names = read_string_array(&mut env, &header_names);
        let values = read_string_array(&mut env, &header_values);
        let headers: Vec<(String, String)> = names.into_iter().zip(values).collect();
        let ct = http_fastpath::fetch_url_to_file(&u, &headers, Path::new(&dp), timeout_ms.max(0) as u64);
        new_jstring_or_null(&mut env, ct)
    }))
    .unwrap_or(std::ptr::null_mut())
}
