# Changelog

## [1.0.4](https://github.com/Capy-Super/CapyTube/releases/tag/v1.0.4) (2026-12-28)

CapyTube 1.0.4 gọn hơn trên máy tính bảng:

- Capy Manager 2.0.4 xoay ngang trên máy tính bảng không còn cột menu lớn bên trái, thay bằng thanh nhỏ ở dưới như khi cầm dọc
- Thẻ CapyTube không còn dính vào thông báo cập nhật trên màn hình thấp
- Bản vá YouTube và Capycro-G giữ nguyên như 1.0.3

---

CapyTube 1.0.4 is tidier on tablets:

- Capy Manager 2.0.4, held sideways on a tablet, no longer has a large menu column on the left; the small bar at the bottom stays, as when held upright
- The CapyTube card no longer touches the update notice on low screens
- The YouTube patches and Capycro-G are the same as in 1.0.3

## [1.0.3](https://github.com/Capy-Super/CapyTube/releases/tag/v1.0.3) (2026-12-15)

CapyTube 1.0.3 gọn và dễ nhìn hơn:

- Vá xong, ứng dụng tên **CapyTube** trên màn hình chính, không còn là "YouTube"
- Capycro-G là dịch vụ chạy ẩn, không còn biểu tượng ngoài màn hình chính (mở từ Cài đặt → Ứng dụng → Capycro-G khi cần; Capycro-G 7.6.1.5)
- Menu kính dùng được trên Android 11, với nền phía sau được làm mờ
- Thanh điều hướng kính dễ đọc hơn ở giao diện sáng; mục đang chọn có viền cam phát sáng và trượt mềm như giọt nước khi chuyển tab
- Hiệu ứng khởi động capybara của CapyTube trở lại
- CapyTube không còn tự khởi động lại ở lần mở đầu tiên sau khi vá
- Capy Manager 2.0.3 tự kiểm tra bản mới mỗi ngày và báo bằng thông báo, không cần bật gì; trên Android 13 trở lên chỉ hỏi quyền thông báo một lần
- Gỡ CapyTube rồi vẫn cài lại được từ Capy Manager (trước đây nút chỉ ghi "Mở CapyTube")

---

CapyTube 1.0.3 is cleaner and easier to read:

- The patched app is called **CapyTube** on the home screen, not "YouTube"
- Capycro-G is a hidden service with no home screen icon (open it from Settings → Apps → Capycro-G when needed; Capycro-G 7.6.1.5)
- Glass menus work on Android 11, with the content behind them blurred
- The glass navigation bar is easier to read in the light theme; the selected tab has a glowing orange rim and moves like a drop of liquid between tabs
- CapyTube's capybara startup animation is back
- CapyTube no longer restarts on its first start after patching
- Capy Manager 2.0.3 checks for updates every day and tells you with a notification, with nothing to turn on; on Android 13 and later it asks for the notification permission once
- CapyTube can be installed again from Capy Manager after it was uninstalled (the button used to say "Open CapyTube" only)

## [1.0.2](https://github.com/Capy-Super/CapyTube/releases/tag/v1.0.2) (2026-12-15)

CapyTube 1.0.2 bật sẵn cử chỉ vuốt khi xem video toàn màn hình:

- Vuốt lên/xuống ở nửa bên trái để chỉnh độ sáng
- Vuốt lên/xuống ở nửa bên phải để chỉnh âm lượng
- Vuốt ngang để kéo thanh tua, thả ra để tua đến đó
- Tuỳ chỉnh hoặc tắt trong **Cài đặt → CapyTube → Cử chỉ → Cử chỉ vuốt**
- Capy Manager 2.0.2 tìm bản cập nhật của chính nó đúng chỗ (Capy Manager 2.0.0 và 2.0.1 vẫn tự cập nhật lên được)
- CapyTube không còn cần Capycro-G chạy ngầm: không còn thông báo "Active in background", không còn nhắc tối ưu pin, không cần cho Capycro-G vào đa nhiệm hay tự khởi động. Khi cần, CapyTube tự đánh thức Capycro-G (Capycro-G 7.6.1.4)
- Đổi lại, CapyTube không nhận thông báo đẩy của YouTube (ví dụ kênh vừa đăng video); bật lại được trong Capycro-G → Cloud Messaging

---

CapyTube 1.0.2 turns on swipe gestures in the fullscreen player:

- Swipe up or down on the left half to change the brightness
- Swipe up or down on the right half to change the volume
- Swipe across to move the seekbar, and release to seek
- Change or turn them off under **Settings → CapyTube → Gestures → Swipe gestures**
- Capy Manager 2.0.2 looks for its own updates in the right place (Capy Manager 2.0.0 and 2.0.1 still update themselves)
- CapyTube no longer needs Capycro-G running in the background: no "Active in background" notification, no battery optimization reminders, no need to keep Capycro-G in recents or let it autostart. CapyTube wakes Capycro-G when it needs it (Capycro-G 7.6.1.4)
- In exchange, CapyTube gets no YouTube push notifications (such as a channel's new video); turn them back on in Capycro-G → Cloud Messaging

## [1.0.1](https://github.com/Capy-Super/CapyTube/releases/tag/v1.0.1) (2026-12-14)

CapyTube 1.0.1 ẩn thanh điều hướng trong Shorts và sửa Capy Manager (2.0.1): nếu CapyTube đã có trên điện thoại, Capy Manager nhận ra ngay và hiện **Mở CapyTube** hoặc **Cập nhật CapyTube**, thay vì mời cài lại từ đầu.

- Trong Shorts, thanh điều hướng được ẩn để không che tiêu đề và nút của video; bấm quay lại để thoát Shorts (bật lại trong **Cài đặt → CapyTube → Shorts → Shorts player**)
- Capy Manager tự cập nhật lên 2.0.1

---

CapyTube 1.0.1 hides the navigation bar in Shorts and fixes Capy Manager (2.0.1): when CapyTube is already on the phone, Capy Manager sees it right away and shows **Open CapyTube** or **Update CapyTube** instead of offering to install it again.

- In Shorts, the navigation bar is hidden so it no longer covers the title and buttons of a Short; press back to leave Shorts (turn it back on under **Settings → CapyTube → Shorts → Shorts player**)
- Capy Manager updates itself to 2.0.1

## [1.0.0](https://github.com/Capy-Super/CapyTube/releases/tag/v1.0.0) (2026-12-14)

CapyTube 1.0 là ứng dụng YouTube chính chủ được vá ngay trên điện thoại: mọi thứ YouTube có, không quảng cáo, thêm rất nhiều tính năng. Bản này gồm Capy Manager 2.0.0, Capycro-G và bộ vá CapyTube 1.0.0.

- Cài Capy Manager, mở lên và bấm **Cài CapyTube**: Capy Manager tự cài Capycro-G (có sẵn bên trong), tự tải YouTube, vá và cài CapyTube
- Android chỉ hỏi xác nhận ở lần cài đầu; từ đó Capy Manager tự cập nhật (Android 11 vẫn hỏi mỗi lần cập nhật)
- Capy Manager cũ sẽ tự cập nhật lên 2.0.0
- CapyTube mới cài cạnh ứng dụng cũ; CapyTube cũ (0.5) có thể gỡ khi bạn đã quen bản mới
- Không quảng cáo, SponsorBlock, phát nền, cửa sổ nhỏ, tải video, Return YouTube Dislike, DeArrow, ẩn Shorts và nhiều tuỳ chọn trong **Cài đặt → CapyTube**

Phần đăng nhập vẫn là thử nghiệm, nên dùng tài khoản phụ. Cần Android 11 trở lên.

---

CapyTube 1.0 is the official YouTube app, patched on your phone: everything YouTube does, without ads, with many more features. This release has Capy Manager 2.0.0, Capycro-G and the CapyTube patches 1.0.0.

- Install Capy Manager, open it and tap **Install CapyTube**: Capy Manager installs Capycro-G (which comes inside it), downloads YouTube, patches it and installs CapyTube
- Android only asks to confirm the first installs; after that Capy Manager keeps them up to date (Android 11 still asks at each update)
- The previous Capy Manager updates itself to 2.0.0
- The new CapyTube installs next to the old app; uninstall CapyTube 0.5 once you are at home in the new one
- No ads, SponsorBlock, background play, picture-in-picture, downloads, Return YouTube Dislike, DeArrow, hiding Shorts and many options under **Settings → CapyTube**

Signing in is still experimental; use a secondary account. Needs Android 11 or later.
