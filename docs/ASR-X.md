# ASR chạy trước và mở video X

## Phạm vi và cách dùng

- Dán link bài X/Twitter công khai hoặc chia sẻ text vào BiliDub. Chỉ lấy MP4 từ CDN `video.twimg.com` qua metadata embed của X; nếu không lấy được, thử API công khai [FxEmbed](https://github.com/FxEmbed/FxEmbed) v2, gửi ID bài công khai (không gửi cookie, khóa hay URL đã ký). Chọn nền tảng bằng tiêu đề Khám phá; X hỗ trợ danh sách media công khai theo @handle qua FxEmbed. Không có đăng nhập X, bình luận, feed cá nhân hay tìm từ khóa (OpenAPI FxEmbed ghi 503). Endpoint bên thứ ba có thể thay đổi hoặc giới hạn bài. Không gửi cookie Bilibili và không đồng bộ lịch sử X vào Bilibili.
- Phụ đề Bilibili đã xác minh luôn được ưu tiên. Nếu API xác nhận không có phụ đề (hoặc X không có track), ASR mới hoạt động. Lỗi tải phụ đề tạm thời không thay thế một track chưa được xác minh bằng ASR.
- Trong Cài đặt → Model ASR chọn Sherpa offline (mặc định), tải runtime riêng nếu chưa có, chọn model đã tải và ngôn ngữ phù hợp. Model Zipformer chạy nhận dạng từng cửa sổ (khởi tạo stream ngắn), SenseVoice INT8 phù hợp nhiều ngôn ngữ. Hai luồng chạy độc lập: 2 thread inference; không thay đổi MPV/Piper.
- API ASR tùy chỉnh: HTTPS base URL tương thích OpenAI, model và key tùy chọn. POST multipart WAV 16 kHz mono lên `/audio/transcriptions`, JSON `text`. Key ASR lưu riêng bằng Android Keystore, gắn với endpoint; không tự chuyển offline sang API hoặc gửi cookie. API chỉ dùng nếu người dùng chọn.
- Chọn ngôn ngữ nguồn; Sáng Tác Việt chỉ dịch Trung. Dùng bộ dịch API đa ngôn ngữ cho Anh/Nhật/Hàn/Quảng Đông. Cấu hình ASR áp dụng cho video tiếp theo.

## Timeline

ASR đọc audio track trực tiếp qua MediaExtractor/MediaCodec (DASH audio nếu có, MP4 muxed nếu không), không thu microphone và không lấy âm thanh TTS. Mỗi cửa sổ tối đa 4 giây, PCM 16k mono; trần lookahead 18 giây. Một worker, một request hoặc inference, không lưu WAV trên đĩa. Cắt im lặng đầu/cuối bằng năng lượng bảo thủ; timestamp ở mức đoạn, không phải word alignment. Cửa sổ có thể cắt từ ở biên. Không phải streaming word-level.

Cue append vào cùng Playback, giữ TTS/translation đang hoạt động và cache key theo nguồn/route/CID/model/ngôn ngữ. Khi seek, tăng generation, loại cue và kết quả cũ ngay, hủy HTTP ASR đang đợi. Khi bị chậm, bỏ cue hết hạn và nhảy trước 2–8 giây theo thời gian xử lý đo được thay vì đọc lại kéo dài; không chặn phát video chờ ASR. Khởi tạo lạnh và đoạn đầu có thể trễ. Không cam kết realtime đến khi đo trên Android.

## Runtime và build

Sherpa-ONNX v2.0.4 AAR static ONNX Runtime, nguồn [upstream release](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4). Tải khoảng 40.1 MiB, lấy đúng ARM64 JNI 25.3 MiB, SHA-256 kiểm tra cả AAR lẫn .so, lưu tách biệt trong filesDir. Thư viện không được gói vào APK Base; không phụ thuộc `libonnxruntime.so` động. API JVM được chuẩn bị từ AAR đã pin bằng `tools/prepare-sherpa.py` (bốn lớp recognizer/stream chuyển lệnh loadLibrary tới loader xác minh file; ABI JNI giữ nguyên). Giấy phép upstream ở assets/SHERPA-LICENSE.txt. Với Gradle IDE tạo jar bằng `python3 tools/prepare-sherpa.py "$DEPS/sherpa.aar" android-tts-bridge/app/libs/sherpa.jar` sau khi fetch deps và tạo thư mục libs. CI compact tự chuẩn bị jar, APK và source vẫn tách riêng. Không đưa AAR hoặc SO vào source export.

Nguồn tham khảo dạng public embed: [yt-dlp Twitter extractor](https://github.com/yt-dlp/yt-dlp/blob/master/yt_dlp/extractor/twitter.py), thông số token public widget. Không tích hợp toàn bộ yt-dlp hoặc GraphQL auth. X fixture kiểm tra ID, HTTPS CDN và token.

## Kiểm tra còn cần thực hiện

Native JNI/MediaCodec, kết nối CDN thực tế, bộ dịch API cho ngôn ngữ ngoài Trung, tốc độ nhận dạng, đồ thị lead/lag, chất lượng audio, pause/seek PiP và RAM/CPU cần kiểm tra trên Android ARM64. Log ASR hiện ghi thời gian xử lý và lead (âm nghĩa là nhận dạng xong sau khi cue bắt đầu). APK ký và release chỉ được xuất khi các gate CI thành công.
