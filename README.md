# ytm-rs Android

[![Tải APK Android 0.6.2](docs/download-apk.svg)](https://github.com/truongsonphan187-cmd/ytm-rs-android/releases/download/v0.6.2/ytm-rs-0.6.2.apk)

Mở tệp **ytm-rs-0.6.2.apk** vừa tải và chọn **Cài đặt** hoặc **Cập nhật**. Đây là bản thử nghiệm ký bằng khóa debug. [Xem thông tin bản phát hành và SHA-256](https://github.com/truongsonphan187-cmd/ytm-rs-android/releases/tag/v0.6.2).

Trình phát nhạc cho Android viết bằng Kotlin, Jetpack Compose và Media3, dựa trên [ytm-rs](https://github.com/grapedjuice/ytm-rs). Tìm bài, nghe nền, điều khiển từ màn hình khóa và mở danh sách Radio ngay trên điện thoại. Ứng dụng kết nối trực tiếp với YouTube qua Internet và chạy độc lập khi PC tắt.

**0.6.2 thử nghiệm** · Android 9 trở lên · [Hướng dẫn build](#build) · [GPL-3.0](LICENSE)

![Trình phát ở chế độ ngang trên máy ảo Android 16](docs/player-android16.png)

## Tình trạng hỗ trợ

| Tính năng | Hoạt động |
| --- | --- |
| Tìm kiếm, nhận liên kết và Radio khách | Dùng được khi chưa đăng nhập. Một số bài có thể bị từ chối phát. |
| Trang chủ và Radio web | Người dùng chọn nhập danh sách đang hiển thị trong YouTube Music. |
| Cá nhân hóa | Phụ thuộc vào kênh đang đăng nhập trên web. Trình phát riêng chưa đồng bộ lịch sử nghe. |
| Quảng cáo | Trang web có thể phát quảng cáo. Chưa xác nhận trải nghiệm với Premium Lite. |

Đã thử trên máy ảo Android 16 và 17 trong quá trình phát triển. Chưa xác minh trên Galaxy S22 Ultra hay A54 chạy One UI. Đây là dự án cộng đồng độc lập với Google và YouTube.

## Mở gợi ý YouTube Music

1. Bấm **Tài khoản web → Đăng nhập trên web**. Chọn tài khoản và kênh YouTube giống trên PC. Kiểm tra tên miền Google và ảnh đại diện của kênh trên trang YouTube Music. Màn hình nhập email chưa chứng minh Google chấp nhận đăng nhập trên thiết bị này.
2. Trên **Trang chủ**, đợi gợi ý xuất hiện rồi bấm **Mở danh sách trong ytm-rs**. App lấy các bài đã tải trên trang, tối đa 200 mục. Các thẻ album, nghệ sĩ và danh sách chưa mở có thể không có đường dẫn bài hát.
3. Chọn một bài để nghe. Nút **Radio web** cạnh bài đã nhập mở danh sách Radio trên web. Bấm **Mở danh sách trong ytm-rs** để xem danh sách, rồi chọn một bài để phát. Trong **Hàng đợi · YouTube Music**, nút **Radio web** vẫn mở đúng nguồn ngay cả sau khi tìm kiếm hay nhận liên kết khác. App giữ nguyên thứ tự và không tự nối Radio khách vào cuối danh sách web.
4. Muốn xóa phiên, vào **Tài khoản web → Xóa phiên web**. Lệnh này dừng phát, bỏ hàng đợi và xóa cookie cùng vùng lưu trữ trang trong WebView của ứng dụng.

Google có thể từ chối đăng nhập bằng trình duyệt nhúng. Không có cách bảo đảm cùng thứ tự với PC. Nếu bị từ chối, dùng **Mở bên ngoài** rồi chia sẻ bài từ YouTube Music vào app. Chia sẻ một bài chỉ chuyển liên kết, không chuyển quyền truy cập tài khoản.

Ứng dụng Kotlin, Compose và Media3. Giao thức tìm kiếm, Radio và phát âm thanh dựa trên [grapedjuice/ytm-rs](https://github.com/grapedjuice/ytm-rs/tree/6a6d49b), đặc biệt là ytm.rs, innertube.rs và stream.rs. Mã phát hành theo GPL-3.0-only. Đây là dự án độc lập.

## Dùng thử

- Tìm bài hoặc chia sẻ một đường dẫn YouTube Music vào ytm-rs. Chạm **Radio khách** để xem trước các gợi ý công khai. Chọn một kết quả tìm kiếm để phát bài đó và tự nối Radio khách. Để xem gợi ý từ trang web cho chính bài đang phát, chạm thanh dưới rồi chọn **Radio web**.
- Radio khách tự tìm thêm khi còn tối đa ba bài và bỏ qua tối đa hai bài liên tiếp nếu bị từ chối phát. Khi phát hoặc nối Radio bị lỗi do mất mạng, app chờ kết nối trở lại tối đa một phút để thử lại. Nếu bài cuối đã phát hết trong khi chờ, app chuyển sang bài mới khi có gợi ý. Khi đã bấm tạm dừng, app không tự phát trở lại.
- Tab **Thư viện** ưu tiên tài khoản YouTube. Tùy chọn mở tệp JSON dùng được với playlist đã xuất từ ytm-rs. Tệp tối đa 4 MiB và 10.000 bài. Giữ tệp trên máy để mở lại. Quên tệp sẽ bỏ quyền đọc đã lưu. Tác vụ này không xóa file hay dừng hàng đợi hiện tại.
- **Gợi ý từ playlist** trộn các danh sách Radio dựa trên tối đa ba bài được chọn ngẫu nhiên và bỏ mã video trùng hoặc đã có trong playlist. Mỗi lượt hiển thị tối đa 60 bài. Hai bản thu của một ca khúc có thể có mã khác nhau.
- Phiên Google trong bản mặc định ở trong WebView. Khi bấm nhập, app đọc mã bài, tên bài và nghệ sĩ từ trang music.youtube.com, không chuyển cookie sang trình phát. Tìm kiếm và luồng âm thanh riêng vẫn dùng chế độ khách, chưa ghi lịch sử lên Google. Trang web có thể phát quảng cáo. Không bảo đảm mọi bài đều phát được.
- Tùy chọn phát triển `-PgoogleApiEnabled=true` bật lại bảng Google Play Services của bản 0.5.1. Phải đăng ký ứng dụng OAuth trước khi dùng tùy chọn đó. Bản WebView mặc định không cần cấu hình OAuth.
- APK debug chỉ dùng để thử, chưa phát hành. Giữ khóa debug cục bộ để cập nhật qua bản cũ. Không đưa khóa vào Git.

## Build

Chuẩn bị Git, JDK 17, Android SDK Platform 37.0 và Build Tools 36.0.0. Đặt `JAVA_HOME` và `ANDROID_HOME` trỏ đến JDK và Android SDK. Dự án có sẵn Gradle Wrapper. Bản mặc định không cần khóa API.

```sh
git clone https://github.com/truongsonphan187-cmd/ytm-rs-android.git
cd ytm-rs-android
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Trên Windows, dùng lệnh sau ở thư mục gốc repo sau khi clone.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Sau khi build, chép `app/build/outputs/apk/debug/app-debug.apk` sang điện thoại và mở tệp để cài. Nếu đã bật USB debugging, có thể dùng `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Android chỉ cho cài đè khi hai bản dùng cùng khóa ký.

Để kiểm tra kết nối thật, đặt `LIVE_MUSIC_TEST=1` và chạy `:app:testDebugUnitTest --rerun-tasks`. Test mạng dùng truy vấn công khai và đọc 8 KiB âm thanh. Tạo APK kiểm thử thiết bị bằng tác vụ `:app:assembleDebugAndroidTest`.

## Đóng góp và báo lỗi

Khi mở [issue](https://github.com/truongsonphan187-cmd/ytm-rs-android/issues), ghi phiên bản app, thiết bị, phiên bản Android, các bước tái hiện và kết quả mong đợi. Che thông tin tài khoản trước khi gửi ảnh. Không gửi cookie, token, khóa ký hoặc URL luồng phát.

## Kiểm tra trước khi dùng hằng ngày

`AutoRadioDeviceTest` chạy ExoPlayer trên Android bằng dữ liệu PCM cục bộ, mô phỏng kết nối và phản hồi máy chủ. Dùng `adb shell am instrument -w -e class dev.son.ytmmobile.AutoRadioDeviceTest dev.son.ytmmobile.test/androidx.test.runner.AndroidJUnitRunner` sau khi cài hai APK thử nghiệm để chạy riêng nhóm này.

Chỉ dùng máy ảo thử nghiệm không có tài khoản cho `MusicPageDeviceTest`. Cài bản debug và APK androidTest rồi chạy `adb shell am instrument -w -e guestTest true dev.son.ytmmobile.test/androidx.test.runner.AndroidJUnitRunner`. Xem thống kê trong logcat với nhãn RadioCheck. Bài thử kiểm tra thứ tự liên kết trên trang, dữ liệu trả về ứng dụng và độ trùng 20 gợi ý đầu với một yêu cầu khách mô phỏng từ mã PC. Kết quả thay đổi theo lần gọi. Đây không phải thử nghiệm trên phiên PC đã đăng nhập.

1. Trên máy Android 17, mở một liên kết bài hát khi app đóng, sau đó chia sẻ một bài nữa khi đang phát. Kiểm tra bài đang phát không bị ngắt.
2. Tua gần cuối bài, về Home và khóa màn hình. Đợi tự chuyển bài, thử nút tai nghe và mở lại app.
3. Nhập JSON có bài trùng, kiểm tra thứ tự, khởi động lại app và thử tạo gợi ý. Kiểm tra Quên tệp.
4. Ghi nhận sự cố theo thời điểm, trạng thái mạng, số lần chuyển bài và thông báo lỗi. Không chia sẻ cookie, mã truy cập hoặc URL luồng phát.
