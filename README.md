# AR Vocabulary Lens — Android prototype

Demo seminar SE405 viết bằng **Kotlin + ARCore + MediaPipe**, không dùng Unity. Mục tiêu: nhận diện từ camera liên tục và đặt thẻ từ vựng tại vị trí trong không gian.

## Đã triển khai trong mã nguồn

- Luồng camera chung từ ARCore; MediaPipe chạy trên thiết bị với EfficientDet-Lite0 int8 đóng gói trong APK.
- Bộ vật demo: **bottle, cup, book, chair, laptop**; lọc confidence từ 0,5, tối đa 5 kết quả/frame.
- Suy luận bất đồng bộ, tối đa một yêu cầu đang xử lý; gửi frame cách nhau ít nhất 150 ms. Đây là cấu hình giới hạn tải, không phải cam kết tốc độ thực tế.
- Nhãn tiếng Anh và bounding box, đổi tọa độ theo xoay/crop của camera, làm mượt kết quả gần nhau; nhãn hết hạn sau 700 ms.
- Chọn từ từ kết quả thực tế, chạm mặt phẳng ngang hướng lên để tạo anchor; tối đa 8 thẻ, có nút xóa.
- Hiển thị chữ bằng cách chiếu vị trí anchor 3D lên lớp vẽ Android; nhãn hướng về người xem, kích thước thay đổi theo khoảng cách với giới hạn để dễ đọc. **Chưa có mesh thẻ 3D hoặc che khuất theo depth.**
- Trạng thái AR/AI, thời gian xử lý AI, số kết quả/giây và tuổi frame khi trả kết quả.
- Xử lý quyền camera, cài ARCore, pause/resume; không gửi hình camera lên server.

## Yêu cầu

- Android Studio, JDK 17 hoặc 21; Android SDK Platform 35, build-tools tương ứng.
- Android 8.0/API 26 trở lên; thiết bị **hỗ trợ ARCore**, Google Play Services for AR và camera sau.
- APK có ABI arm64-v8a/x86_64. Kiểm thử cuối cần điện thoại thật; emulator không chứng minh chất lượng nhận diện/AR ngoài đời.
- Internet cho lần sync/build đầu và nếu điện thoại cần cài/cập nhật Google Play Services for AR. Mô hình nhận diện đã có sẵn trong APK.
- Danh sách thiết bị: https://developers.google.com/ar/devices

## Mở và build

Mở chính thư mục `ar-vocabulary-android` trong Android Studio, đợi Gradle sync và chọn cấu hình `app`.

Trên Windows, dùng PowerShell tại project:

```powershell
.\build.ps1
```

Script chạy `assembleDebug`, `testDebugUnitTest`, `lintDebug`. Có thể truyền đường dẫn của máy khác:

```powershell
.\build.ps1 -SdkPath 'D:\Android\Sdk' -JavaHome 'C:\Program Files\Android\Android Studio\jbr'
```

`local.properties` là cấu hình máy cá nhân, được bỏ qua khi commit. Script gọi Gradle Wrapper bằng classpath tương đối để tránh lỗi launcher `.bat` khi project nằm trong đường dẫn tiếng Việt. Nếu chính sách PowerShell của máy chặn script, mở project bằng Android Studio và chạy các Gradle task tương ứng.

APK debug: `app/build/outputs/apk/debug/app-debug.apk`.

## Cài lên điện thoại

1. Bật Developer options và USB debugging, kết nối USB; xác nhận quyền debug trên điện thoại.
2. Chọn máy trong Android Studio → Run. Hoặc dùng `adb install -r app/build/outputs/apk/debug/app-debug.apk` với adb trong Android SDK.
3. Cấp quyền camera và hoàn tất cài Google Play Services for AR nếu ứng dụng yêu cầu.

## Kịch bản dùng bản đầu

1. Chuẩn bị cốc, chai, sách, ghế hoặc laptop ở nơi đủ sáng, cạnh mặt bàn có họa tiết.
2. Mở app và lia chậm để AR định vị. Nhãn xanh xuất hiện quanh vật nhận diện được.
3. Chạm vào khung hoặc nút tên vật ở dưới để chọn từ.
4. Bấm **Đặt thẻ AR**, rồi chạm lên vùng mặt bàn đã phát hiện. Tâm xanh chỉ báo có mặt phẳng tại tâm; điểm chạm khác vẫn được hit-test riêng.
5. Khi đặt thành công, nhãn vàng có hậu tố **AR** xuất hiện. Di chuyển điện thoại để quan sát vị trí neo.
6. Bấm **Xong đặt thẻ** để quay lại chọn từ. **Xóa thẻ** xóa tất cả anchor.

Thẻ giữ vị trí trên mặt bàn khi cốc di chuyển. Đó là giới hạn có chủ đích của demo, không phải theo dõi vật 3D. Thẻ không lưu qua lần đóng ứng dụng/phiên AR mới.

## Phân công tiếp theo

| Thành viên | Các file chính | Việc tiếp theo |
|---|---|---|
| TV1 | MainActivity, DetectionOverlay, CameraBackground | Chạy app trên máy, kiểm tra giao diện/chuyển chế độ và phối hợp tích hợp |
| TV2 | FrameDetector, Geometry | Thử bộ vật, kiểm tra xoay/bounding box, điều chỉnh confidence/chu kỳ xử lý dựa trên số đo |
| TV3 | ArRenderer, docs/DEVICE_TEST.md | Kiểm tra mặt phẳng/anchor, mất tracking, pause/resume, xác nhận thiết bị demo |

Đây là bản triển khai đầu để kiểm thử, chưa phải demo đã nghiệm thu ngày 14/10. Xem `docs/STATUS.md` để biết kiểm tra nào đã thực sự chạy.

## Cấu trúc

- `CameraBackground.kt`: hiển thị texture camera bằng OpenGL ES.
- `ArRenderer.kt`: phiên AR, cung cấp frame, hit-test, anchor và phép chiếu nhãn.
- `FrameDetector.kt`: chuyển YUV → RGB, xoay ảnh, MediaPipe và vòng đời ảnh.
- `Geometry.kt`: biến đổi kết quả detector về tọa độ màn hình và làm mượt.
- `DetectionOverlay.kt`: khung/nhãn/thẻ AR và tương tác.
- `MainActivity.kt`: giao diện và vòng đời Android/ARCore.
- `GeometryTest.kt`: kiểm tra hướng xoay, crop preview và tránh làm mượt nhầm lớp vật.

Xem `THIRD_PARTY.md` cho nguồn dependency, model và checksum.
