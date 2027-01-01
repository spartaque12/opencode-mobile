//! tinyasr (https://github.com/dkaraush/tinyasr, Apache 2.0) for the Kotlin side: almost.ears.Native.
//! One thread loads the models and drives the session, so nothing here is locked. Events go over as plain lines:
//!   C<words>   final words, appended
//!   P<words>   words not final yet, they replace the previous P
//!   R<words>   replaces everything said so far
//!   E<p>       a pause: how likely the sentence ended, 0 to 1
//! Words are separated by U+001F; a word that joins the one before it without a space starts with U+001E.
//! The handful of JNI functions used are called by their place in the JNI table (fixed by its specification), which
//! saves a dependency.
#![allow(clippy::missing_safety_doc)]

use std::cell::RefCell;
use std::ffi::{CStr, c_char, c_void};

use tinyasr::{Event, Models, Options, SAMPLE_RATE, Session, Word};

type Env = *mut *const *const c_void;
type Obj = *mut c_void;

const GET_STRING_UTF_CHARS: usize = 169;
const RELEASE_STRING_UTF_CHARS: usize = 170;
const GET_ARRAY_LENGTH: usize = 171;
const NEW_BYTE_ARRAY: usize = 176;
const GET_FLOAT_ARRAY_REGION: usize = 205;
const SET_BYTE_ARRAY_REGION: usize = 208;

thread_local!(static WHY: RefCell<String> = const { RefCell::new(String::new()) });

fn failed(why: impl Into<String>) -> i64 {
    WHY.with(|w| *w.borrow_mut() = why.into());
    0
}

/// SAFETY: env is the JNIEnv of this thread and F is the type of the function at that place.
unsafe fn jni<F: Copy>(env: Env, at: usize) -> F {
    unsafe { std::mem::transmute_copy::<*const c_void, F>(&*(*env).add(at)) }
}

unsafe fn string(env: Env, s: Obj) -> String {
    if s.is_null() {
        return String::new();
    }
    unsafe {
        let get: extern "system" fn(Env, Obj, *mut u8) -> *const c_char = jni(env, GET_STRING_UTF_CHARS);
        let free: extern "system" fn(Env, Obj, *const c_char) = jni(env, RELEASE_STRING_UTF_CHARS);
        let p = get(env, s, std::ptr::null_mut());
        if p.is_null() {
            return String::new();
        }
        let out = CStr::from_ptr(p).to_string_lossy().into_owned();
        free(env, s, p);
        out
    }
}

/// As bytes: NewStringUTF wants Java's own kind of UTF-8.
unsafe fn bytes(env: Env, s: &str) -> Obj {
    unsafe {
        let new: extern "system" fn(Env, i32) -> Obj = jni(env, NEW_BYTE_ARRAY);
        let set: extern "system" fn(Env, Obj, i32, i32, *const u8) = jni(env, SET_BYTE_ARRAY_REGION);
        let a = new(env, s.len() as i32);
        if !a.is_null() {
            set(env, a, 0, s.len() as i32, s.as_ptr());
        }
        a
    }
}

pub fn lines(events: Vec<Event>) -> String {
    let mut out = String::new();
    for e in events {
        match e {
            Event::Commit(w) => put(&mut out, 'C', w),
            Event::Replace(w) => put(&mut out, 'R', w),
            Event::Partial { open, tail } => put(&mut out, 'P', open.into_iter().chain(tail).collect()),
            Event::Eou { p, .. } => out.push_str(&format!("E{p:.3}\n")),
        }
    }
    out
}

fn put(out: &mut String, kind: char, words: Vec<Word>) {
    out.push(kind);
    for (i, w) in words.iter().enumerate() {
        if i > 0 {
            out.push('\u{1f}');
        }
        if w.join {
            out.push('\u{1e}');
        }
        out.extend(w.text.chars().filter(|c| !c.is_control()));
    }
    out.push('\n');
}

pub fn load(asr: &str, vad: &str, threads: usize) -> Result<Models, String> {
    let mut m = Models::load_file(asr, vad)?;
    m.set_threads(threads);
    Ok(m)
}

pub fn open<'m>(m: &'m Models, lang: &str) -> Result<Session<'m>, String> {
    // on a slow device the re-decodes space themselves out by how long they really take
    let start = std::time::Instant::now();
    let opt = Options { clock: Some(Box::new(move || start.elapsed().as_secs_f64())), ..Options::default() };
    let mut s = Session::new(m, lang, opt)?;
    // speech that starts at the very first sample loses its first word without a lead-in
    s.push(&[0.0; SAMPLE_RATE as usize * 3 / 10]);
    Ok(s)
}

#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_almost_ears_Native_load(env: Env, _: Obj, asr: Obj, vad: Obj, threads: i32) -> i64 {
    let (asr, vad) = unsafe { (string(env, asr), string(env, vad)) };
    match load(&asr, &vad, threads.clamp(1, 8) as usize) {
        Ok(m) => Box::into_raw(Box::new(m)) as i64,
        Err(e) => failed(e),
    }
}

/// Why the last load or open on this thread gave 0.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_almost_ears_Native_why(env: Env, _: Obj) -> Obj {
    let why = WHY.with(|w| w.borrow().clone());
    unsafe { bytes(env, &why) }
}

/// The codes of the languages in the file, one a line.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_almost_ears_Native_langs(env: Env, _: Obj, m: i64) -> Obj {
    let all = unsafe { (m as *const Models).as_ref() }.map(|m| m.langs().join("\n")).unwrap_or_default();
    unsafe { bytes(env, &all) }
}

/// The session borrows the models: close it before free.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_almost_ears_Native_open(env: Env, _: Obj, m: i64, lang: Obj) -> i64 {
    let lang = unsafe { string(env, lang) };
    let Some(m) = (unsafe { (m as *const Models).as_ref() }) else { return failed("no models") };
    let m: &'static Models = m;
    match open(m, &lang) {
        Ok(s) => Box::into_raw(Box::new(s)) as i64,
        Err(e) => failed(e),
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_almost_ears_Native_push(env: Env, _: Obj, s: i64, pcm: Obj, n: i32) -> Obj {
    let Some(s) = (unsafe { (s as *mut Session<'static>).as_mut() }) else { return std::ptr::null_mut() };
    let mut x = Vec::new();
    unsafe {
        let len: extern "system" fn(Env, Obj) -> i32 = jni(env, GET_ARRAY_LENGTH);
        let get: extern "system" fn(Env, Obj, i32, i32, *mut f32) = jni(env, GET_FLOAT_ARRAY_REGION);
        let n = n.clamp(0, len(env, pcm));
        x.resize(n as usize, 0f32);
        get(env, pcm, 0, n, x.as_mut_ptr());
        bytes(env, &lines(s.push(&x)))
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_almost_ears_Native_finish(env: Env, _: Obj, s: i64) -> Obj {
    let Some(s) = (unsafe { (s as *mut Session<'static>).as_mut() }) else { return std::ptr::null_mut() };
    unsafe { bytes(env, &lines(s.finish())) }
}

#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_almost_ears_Native_close(_: Env, _: Obj, s: i64) {
    if s != 0 {
        drop(unsafe { Box::from_raw(s as *mut Session<'static>) });
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_almost_ears_Native_free(_: Env, _: Obj, m: i64) {
    if m != 0 {
        drop(unsafe { Box::from_raw(m as *mut Models) });
    }
}
