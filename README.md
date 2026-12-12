# CapyTube

Ứng dụng xem YouTube cho Android: không quảng cáo, nhẹ, giao diện kính trong. Viết mới hoàn toàn bằng Kotlin và Jetpack Compose, không vá APK của YouTube.

**[Tải bản mới nhất](https://github.com/CodeForFee/CapyTube/releases/latest)** (Android 13 trở lên, arm64). App tự báo và tải khi có bản mới.

## Có gì

- **Không quảng cáo.** App không gọi quảng cáo, và chỉ hiện những loại nội dung nó biết: video, Shorts, kênh, playlist. Đoạn tài trợ trong video được bỏ qua nhờ [SponsorBlock](https://sponsor.ajay.app).
- **Xem:** tự đổi chất lượng tới 4K, live, Shorts, phát nền, cửa sổ nhỏ, hàng đợi, tốc độ, lặp một đoạn, hẹn giờ tắt, bỏ khoảng lặng, chụp khung hình.
- **Phụ đề song ngữ** và tìm chữ trong lời thoại, gõ không dấu cũng được.
- **Tải về** để xem khi không có mạng.
- **Feed của bạn:** chặn kênh và từ khóa, ẩn Shorts, ẩn video đã xem, nhắc nghỉ.
- **Nhớ theo từng kênh:** tốc độ, chất lượng, phụ đề.
- Số dislike, tiêu đề không giật tít, sao lưu, nhập kênh từ NewPipe.

## Đăng nhập

Không cần đăng nhập để xem. Nếu muốn, có thể dùng [MicroG RE](https://github.com/MorpheApp/MicroG-RE) hoặc trang đăng nhập của Google. App chỉ gọi microG khi đang mở trên màn hình, nên **không cần cho microG chạy nền**.

Phần này còn thử nghiệm. Đây không phải ứng dụng chính thức, tài khoản có thể gặp rủi ro, nên hãy thử với tài khoản phụ.

## Giới hạn

- Chưa phát được video dành cho trẻ em, riêng tư hoặc giới hạn tuổi.
- Không mở được nội dung phải trả tiền: video hội viên, phim, 1080p Premium.
- YouTube thay đổi thường xuyên. App có hai nguồn phát độc lập, nhưng vẫn có thể hỏng tới khi có bản cập nhật.

## Quyền riêng tư

Không có máy chủ riêng, không theo dõi. App kết nối tới YouTube; SponsorBlock và DeArrow (chỉ gửi 4 ký tự đầu của mã băm); Return YouTube Dislike (mã video); GitHub (kiểm tra cập nhật); và Google Translate khi bật phụ đề song ngữ.

## Tự build

Cần JDK 21 và Android SDK 37.

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest
CAPY_LIVE=1 ./gradlew testDebugUnitTest --tests '*LiveYouTubeTest*'   # kiểm tra với YouTube thật
```

Bản phát hành do GitHub Actions build khi có tag `v*`.

## Giấy phép

[GPL-3.0](LICENSE). Thành phần của bên thứ ba: [NOTICE](NOTICE). CapyTube không liên kết với YouTube hay Google.
