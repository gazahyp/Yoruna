//! Functions that Kotlin calls. The matching declarations are in
//! `mihon.core.archive.NativeZip` and `tachiyomi.core.common.util.system.NativePages`.
//!
//! Kotlin owns the memory map and every handle. It guarantees that a handle is
//! used only while its archive is open, and is freed once.

use std::io::Read;
use std::panic::{catch_unwind, AssertUnwindSafe};

use jni::objects::{JByteArray, JClass, JObjectArray, JString};
use jni::sys::{jboolean, jbyteArray, jint, jlong, jobjectArray};
use jni::JNIEnv;

use crate::pages::{self, Side};
use crate::zip::{Archive, EntryStream};

const CHUNK: usize = 64 * 1024;

struct Stream {
    entry: EntryStream<'static>,
    chunk: Vec<u8>,
}

fn guard<T>(fallback: T, work: impl FnOnce() -> Option<T>) -> T {
    catch_unwind(AssertUnwindSafe(work)).ok().flatten().unwrap_or(fallback)
}

fn handle<T>(value: T) -> jlong {
    Box::into_raw(Box::new(value)) as usize as jlong
}

unsafe fn borrow<'a, T>(handle: jlong) -> Option<&'a T> {
    (handle as usize as *const T).as_ref()
}

unsafe fn free<T>(handle: jlong) {
    if handle != 0 {
        drop(Box::from_raw(handle as usize as *mut T));
    }
}

/// Returns 0 when this file needs libarchive.
#[no_mangle]
pub extern "system" fn Java_mihon_core_archive_NativeZip_open(
    _env: JNIEnv,
    _class: JClass,
    address: jlong,
    size: jlong,
) -> jlong {
    guard(0, || {
        let size = usize::try_from(size).ok()?;
        if address == 0 || size == 0 {
            return None;
        }
        // SAFETY: Kotlin maps exactly `size` readable bytes and unmaps them only after `close`.
        let data: &'static [u8] =
            unsafe { std::slice::from_raw_parts(address as usize as *const u8, size) };
        Archive::open(data).map(handle)
    })
}

#[no_mangle]
pub extern "system" fn Java_mihon_core_archive_NativeZip_close(
    _env: JNIEnv,
    _class: JClass,
    archive: jlong,
) {
    guard((), || {
        unsafe { free::<Archive<'static>>(archive) };
        Some(())
    })
}

/// Names in file order. `isFile` tells plain files from folders and links.
#[no_mangle]
pub extern "system" fn Java_mihon_core_archive_NativeZip_names(
    mut env: JNIEnv,
    _class: JClass,
    archive: jlong,
) -> jobjectArray {
    guard(std::ptr::null_mut(), || {
        let archive = unsafe { borrow::<Archive<'static>>(archive) }?;
        let list = archive.entries();
        let out: JObjectArray = env
            .new_object_array(list.len().try_into().ok()?, "java/lang/String", jni::objects::JObject::null())
            .ok()?;
        for (i, entry) in list.iter().enumerate() {
            let name = env.new_string(&entry.name).ok()?;
            env.set_object_array_element(&out, i as jint, &name).ok()?;
            env.delete_local_ref(name).ok()?;
        }
        Some(out.into_raw())
    })
}

#[no_mangle]
pub extern "system" fn Java_mihon_core_archive_NativeZip_isFile(
    _env: JNIEnv,
    _class: JClass,
    archive: jlong,
    index: jint,
) -> jboolean {
    guard(0, || {
        let archive = unsafe { borrow::<Archive<'static>>(archive) }?;
        Some(archive.entries().get(usize::try_from(index).ok()?)?.is_file.into())
    })
}

#[no_mangle]
pub extern "system" fn Java_mihon_core_archive_NativeZip_find(
    mut env: JNIEnv,
    _class: JClass,
    archive: jlong,
    name: JString,
) -> jint {
    guard(-1, || {
        let archive = unsafe { borrow::<Archive<'static>>(archive) }?;
        let name: String = env.get_string(&name).ok()?.into();
        archive.find(&name)?.try_into().ok()
    })
}

/// Returns 0 when this entry needs libarchive.
#[no_mangle]
pub extern "system" fn Java_mihon_core_archive_NativeZip_openEntry(
    _env: JNIEnv,
    _class: JClass,
    archive: jlong,
    index: jint,
) -> jlong {
    guard(0, || {
        let archive = unsafe { borrow::<Archive<'static>>(archive) }?;
        let entry = archive.stream(usize::try_from(index).ok()?)?;
        Some(handle(Stream { entry, chunk: Vec::new() }))
    })
}

/// Returns the number of bytes read, -1 at the end, -2 when the data is damaged.
#[no_mangle]
pub extern "system" fn Java_mihon_core_archive_NativeZip_readEntry(
    env: JNIEnv,
    _class: JClass,
    stream: jlong,
    target: JByteArray,
    offset: jint,
    length: jint,
) -> jint {
    guard(-2, || {
        // SAFETY: Kotlin holds the stream's lock, so this is the only user.
        let stream = unsafe { (stream as usize as *mut Stream).as_mut() }?;
        let want = usize::try_from(length).ok()?.min(CHUNK);
        if stream.chunk.len() < want {
            stream.chunk.resize(want, 0);
        }
        let n = stream.entry.read(&mut stream.chunk[..want]).ok()?;
        if n == 0 {
            return Some(-1);
        }
        let chunk = &stream.chunk[..n];
        // SAFETY: u8 and i8 have the same layout.
        let signed = unsafe { std::slice::from_raw_parts(chunk.as_ptr().cast::<i8>(), n) };
        env.set_byte_array_region(&target, offset, signed).ok()?;
        Some(n as jint)
    })
}

#[no_mangle]
pub extern "system" fn Java_mihon_core_archive_NativeZip_closeEntry(
    _env: JNIEnv,
    _class: JClass,
    stream: jlong,
) {
    guard((), || {
        unsafe { free::<Stream>(stream) };
        Some(())
    })
}

fn edit(
    env: &JNIEnv,
    page: &JByteArray,
    work: impl FnOnce(&[u8]) -> Option<Vec<u8>>,
) -> jbyteArray {
    guard(std::ptr::null_mut(), || {
        let bytes = env.convert_byte_array(page).ok()?;
        let out = work(&bytes)?;
        Some(env.byte_array_from_slice(&out).ok()?.into_raw())
    })
}

fn side(right: jboolean) -> Side {
    if right != 0 {
        Side::Right
    } else {
        Side::Left
    }
}

#[no_mangle]
pub extern "system" fn Java_tachiyomi_core_common_util_system_NativePages_split(
    env: JNIEnv,
    _class: JClass,
    page: JByteArray,
    right: jboolean,
) -> jbyteArray {
    edit(&env, &page, |b| pages::split_in_half(b, side(right)))
}

#[no_mangle]
pub extern "system" fn Java_tachiyomi_core_common_util_system_NativePages_stack(
    env: JNIEnv,
    _class: JClass,
    page: JByteArray,
    right_first: jboolean,
) -> jbyteArray {
    edit(&env, &page, |b| pages::split_and_merge(b, side(right_first)))
}

#[no_mangle]
pub extern "system" fn Java_tachiyomi_core_common_util_system_NativePages_rotate(
    env: JNIEnv,
    _class: JClass,
    page: JByteArray,
    degrees: jint,
) -> jbyteArray {
    edit(&env, &page, |b| pages::rotate(b, degrees))
}
