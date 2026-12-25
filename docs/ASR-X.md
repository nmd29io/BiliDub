# ASR chạy trước và mở video X

## Phạm vi và cách dùng

- Dán link bài X/Twitter công khai hoặc chia sẻ text vào BiliDub. `XSource` dùng guest token hoặc phiên tài khoản X tự đăng nhập, lấy `TweetResultByRestId` tại `x.com` và chọn MP4 HTTPS từ `video.twimg.com`. Không gửi cookie tới CDN/MPV/ASR, không gọi FxEmbed/Sotwe. Hỗ trợ video native, unified card, VMAP và media bài trích dẫn/repost công khai đã xác minh; không xử lý live, HLS-only, bài bị hạn chế/riêng tư hoặc video ngoài X.
- Chọn nền tảng qua tiêu đề Khám phá. X → Đăng nhập hoặc Cài đặt → Tài khoản X mở WebView chỉ dùng trang X chính thức; cần đăng nhập trực tiếp X (không hỗ trợ đăng nhập Google ngoài miền). Cookie phiên tối thiểu được lưu AES-GCM với Android Keystore, tách khỏi Bilibili, WebView cookie/storage được xóa sau khi đóng. Không lưu mật khẩu trong BiliDub. Đăng xuất xóa phiên và danh sách X.
- Khi có phiên, `XTimeline` dùng HomeTimeline / HomeLatestTimeline, SearchTimeline (Media/People), UserByScreenName + UserVideoTimeline. Danh sách chỉ hiển thị video công khai có media native; tìm tài khoản có thể mở profile. Guest thử @handle nhưng video timeline có thể cần đăng nhập (thử guest thực tế: UserByScreenName thành công, UserVideoTimeline HTTP 404). Không gửi bài, thích, bình luận hay truy cập bookmark. Query ID/quyền truy cập có thể đổi, báo lỗi rõ, không chuyển bên thứ ba.
- Session request có thể dùng header transaction ID tính từ metadata web và JS công khai của X theo QuaX/XClientTransaction; chỉ fetch HTTPS x.com/home và asset abs.twimg.com không kèm cookie, cache bộ tạo trong RAM. Nếu không tải được metadata ký, thử request session thường một lần, không vượt giới hạn/rate limit; không log token, cookie hay URL đã ký.
- Phụ đề Bilibili đã xác minh luôn được ưu tiên. Nếu API xác nhận không có phụ đề (hoặc X không có track), ASR mới hoạt động. Lỗi tải phụ đề tạm thời không thay thế một track chưa được xác minh bằng ASR.
- Trong Cài đặt → Model ASR chọn Sherpa offline (mặc định), tải runtime riêng nếu chưa có, chọn model đã tải và ngôn ngữ phù hợp. Model Zipformer chạy nhận dạng từng cửa sổ (khởi tạo stream ngắn), SenseVoice INT8 phù hợp nhiều ngôn ngữ. Hai luồng chạy độc lập: 2 thread inference; không thay đổi MPV/Piper.
- API ASR tùy chỉnh: HTTPS base URL tương thích OpenAI, model và key tùy chọn. POST multipart WAV 16 kHz mono lên `/audio/transcriptions`, JSON `text`. Key ASR lưu riêng bằng Android Keystore, gắn với endpoint; không tự chuyển offline sang API hoặc gửi cookie. API chỉ dùng nếu người dùng chọn.
- Chọn ngôn ngữ nguồn; Sáng Tác Việt chỉ dịch Trung. Dùng bộ dịch API đa ngôn ngữ cho Anh/Nhật/Hàn/Quảng Đông. Cấu hình ASR áp dụng cho video tiếp theo.

## Timeline

ASR đọc audio track trực tiếp qua MediaExtractor/MediaCodec (DASH audio nếu có, MP4 muxed nếu không), không thu microphone và không lấy âm thanh TTS. Mỗi cửa sổ tối đa 4 giây, PCM 16k mono; trần lookahead 18 giây. Một worker, một request hoặc inference, không lưu WAV trên đĩa. Cắt im lặng đầu/cuối bằng năng lượng bảo thủ; loại kết quả chỉ gồm dấu câu/ký hiệu/định dạng trước khi đưa vào timeline, giữ câu ngắn có chữ/số; timestamp ở mức đoạn, không phải word alignment. Cửa sổ có thể cắt từ ở biên. Không phải streaming word-level.

Cue append vào cùng Playback, giữ TTS/translation đang hoạt động và cache key theo nguồn/route/CID/model/ngôn ngữ. Khi seek, tăng generation, loại cue và kết quả cũ ngay, hủy HTTP ASR đang đợi. Khi bị chậm, bỏ cue hết hạn và nhảy trước 2–8 giây theo thời gian xử lý đo được thay vì đọc lại kéo dài; không chặn phát video chờ ASR. Khởi tạo lạnh và đoạn đầu có thể trễ. Không cam kết realtime đến khi đo trên Android.

## Runtime và build

Sherpa-ONNX v2.0.4 AAR static ONNX Runtime, nguồn [upstream release](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4). Tải khoảng 40.1 MiB, lấy đúng ARM64 JNI 25.3 MiB, SHA-256 kiểm tra cả AAR lẫn .so, lưu tách biệt trong filesDir. Thư viện không được gói vào APK Base; không phụ thuộc `libonnxruntime.so` động. API JVM được chuẩn bị từ AAR đã pin bằng `tools/prepare-sherpa.py` (bốn lớp recognizer/stream chuyển lệnh loadLibrary tới loader xác minh file; ABI JNI giữ nguyên). Giấy phép upstream ở assets/SHERPA-LICENSE.txt. Với Gradle IDE tạo jar bằng `python3 tools/prepare-sherpa.py "$DEPS/sherpa.aar" android-tts-bridge/app/libs/sherpa.jar` sau khi fetch deps và tạo thư mục libs. CI compact tự chuẩn bị jar, APK và source vẫn tách riêng. Không đưa AAR hoặc SO vào source export.

Nguồn tham khảo: [yt-dlp 2026.12.12 Twitter extractor](https://github.com/yt-dlp/yt-dlp/blob/2026.12.12/yt_dlp/extractor/twitter.py) (Unlicense), [QuaX](https://github.com/Teskann/QuaX) (MIT), [XClientTransaction](https://github.com/iSarabjitDhiman/XClientTransaction) (MIT), [tweetkit-x](https://github.com/nsozturk/tweetkit-x) (Following request shape), [x-cli](https://github.com/tamnd/x-cli) (kiến trúc phân cấp, không sao chép AGPL). Dùng guest/session GraphQL đọc trực tiếp, không tích hợp runtime yt-dlp. Query ID/feature flags có thể thay đổi; dừng khi bị từ chối hoặc rate limit. Fixture kiểm tra ID, media native/unified card/VMAP, CDN, HTTP từ chối và ASR handoff.

## Kiểm tra còn cần thực hiện

Native JNI/MediaCodec, kết nối CDN thực tế, bộ dịch API cho ngôn ngữ ngoài Trung, tốc độ nhận dạng, đồ thị lead/lag, chất lượng audio, pause/seek PiP và RAM/CPU cần kiểm tra trên Android ARM64. Log ASR hiện ghi thời gian xử lý và lead (âm nghĩa là nhận dạng xong sau khi cue bắt đầu). APK ký và release chỉ được xuất khi các gate CI thành công.
