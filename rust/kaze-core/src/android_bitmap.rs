#[cfg(target_os = "android")]
pub mod imp {
    use jni::sys::{jobject, JNIEnv};
    use std::ffi::c_void;

    pub const ANDROID_BITMAP_RESULT_SUCCESS: i32 = 0;
    pub const ANDROID_BITMAP_FORMAT_RGBA_8888: i32 = 1;
    pub const ANDROID_BITMAP_FORMAT_RGB_565: i32 = 4;

    #[repr(C)]
    #[derive(Debug, Default, Clone, Copy)]
    pub struct AndroidBitmapInfo {
        pub width: u32,
        pub height: u32,
        pub stride: u32,
        pub format: i32,
        pub flags: u32,
    }

    extern "C" {
        pub fn AndroidBitmap_getInfo(
            env: *mut JNIEnv,
            jbitmap: jobject,
            info: *mut AndroidBitmapInfo,
        ) -> i32;

        pub fn AndroidBitmap_lockPixels(
            env: *mut JNIEnv,
            jbitmap: jobject,
            addr_ptr: *mut *mut c_void,
        ) -> i32;

        pub fn AndroidBitmap_unlockPixels(env: *mut JNIEnv, jbitmap: jobject) -> i32;
    }

    /// RAII guard that guarantees `AndroidBitmap_unlockPixels` is always called.
    pub struct LockedBitmap {
        env: *mut JNIEnv,
        bitmap: jobject,
        pub info: AndroidBitmapInfo,
        pub ptr: *const u8,
    }

    impl LockedBitmap {
        /// # Safety
        /// `env` must be a valid JNIEnv pointer and `bitmap` a valid non-null `android.graphics.Bitmap`.
        pub unsafe fn lock(env: *mut JNIEnv, bitmap: jobject) -> Option<Self> {
            if env.is_null() || bitmap.is_null() {
                return None;
            }
            let mut info = AndroidBitmapInfo::default();
            if AndroidBitmap_getInfo(env, bitmap, &mut info) != ANDROID_BITMAP_RESULT_SUCCESS {
                return None;
            }
            if info.width == 0 || info.height == 0 || info.stride == 0 {
                return None;
            }
            let mut addr: *mut c_void = std::ptr::null_mut();
            if AndroidBitmap_lockPixels(env, bitmap, &mut addr) != ANDROID_BITMAP_RESULT_SUCCESS
                || addr.is_null()
            {
                return None;
            }
            Some(Self {
                env,
                bitmap,
                info,
                ptr: addr as *const u8,
            })
        }

        pub fn bytes(&self) -> &[u8] {
            let total = (self.info.stride as usize).saturating_mul(self.info.height as usize);
            unsafe { std::slice::from_raw_parts(self.ptr, total) }
        }
    }

    impl Drop for LockedBitmap {
        fn drop(&mut self) {
            unsafe {
                let _ = AndroidBitmap_unlockPixels(self.env, self.bitmap);
            }
        }
    }
}
