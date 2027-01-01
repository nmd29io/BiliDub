
// BiliDub: official DongLao English frontend uses the G2P stage without VI normalization.
#[no_mangle]
pub unsafe extern "C" fn bilidub_sea_g2p_raw(handle: *const SeaG2p, text: *const c_char) -> *mut c_char {
    unsafe { with_text(handle, text, "g2p_raw", |g2p, input| g2p.engine.phonemize(input)) }
}
