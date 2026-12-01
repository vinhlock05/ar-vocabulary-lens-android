# Trạng thái — cập nhật 02/12/2026

## Sửa đặt thẻ — 02/12/2026

- **Thử lại 1,5 giây** thay vì chỉ thử một khung hình khi chạm khung; trong lúc chờ báo "Đang tìm mặt bàn dưới vật".
- **Lề 10 cm** quanh vùng bàn đã quét: chỗ ngay dưới vật thường được quét sau cùng.
- **Neo ở tâm đáy vật:** đo bề rộng vật bằng 2 tia ở mép dưới, dời điểm mép trước vào trong nửa bề rộng (tối đa 10 cm), để đi vòng quanh thẻ vẫn ở dưới vật.
- Dòng trạng thái không còn đếm mặt phẳng ("đã thấy mặt bàn"); bỏ qua plane đã bị gộp (subsumed) khi đếm và khi hit-test.
- Mất tracking: thẻ tạm ẩn, thanh trạng thái báo "thẻ vẫn được giữ"; anchor `STOPPED` bị xóa kèm thông báo.
- `build.ps1`: build + 23/23 unit test + lint đạt; đã cài lên máy `2511FPC34G`; người dùng thử trên máy và xác nhận ổn (02/12).

## Bản v2 cho seminar — 28/11/2026

- **Tương tác mới:** chạm khung nhận diện → thẻ tự neo trên mặt bàn trước vật (hit-test ngay dưới khung, rồi sát mép dưới). Chạm lại cùng từ → thẻ dời chỗ, không nhân bản.
- **Thẻ từ vựng:** từ + phiên âm IPA (Anh-Anh) + nghĩa tiếng Việt cho 5 vật.
- **Giao diện trình chiếu** theo style slide: dải 4 bước TRACKING → MẶT PHẲNG → NHẬN DIỆN → ANCHOR, câu gợi ý bước tiếp theo, lý do mất tracking bằng tiếng Việt; số đo ẩn sau "ⓘ CHI TIẾT".
- **Tăng tốc tiền xử lý ảnh** (chép plane ra mảng, không giảm độ phân giải): đo nhanh trên cùng máy, ~10 giây mỗi lần, máy đang sạc — tiền xử lý ~170 ms → ~20 ms; kết quả/giây ~3,9 → ~6; tuổi frame ~120 ms. Chưa phải số chính thức: chờ lượt chạy 10 phút (`tools/record_metrics.ps1`).
- Log `ARVL_METRICS` mỗi giây phục vụ đo; checklist nghiệm thu ở [NGHIEM_THU_DEMO_CUOI.md](NGHIEM_THU_DEMO_CUOI.md); hướng dẫn đọc code ở [DOC_HIEU_SOURCE.md](DOC_HIEU_SOURCE.md).
- `build.ps1`: build + 15/15 unit test + lint đạt. Đã cài và mở trên máy `2511FPC34G` (Android 16): không crash, giao diện hiển thị đúng. **Chưa chạy đủ các cổng nghiệm thu** (kịch bản ×3, 5×10, 10 phút).

## Lịch sử — bản đầu 18/09/2026

## Thử trên điện thoại — 31/10/2026

- Sau phản hồi khung/tên bị nhấp nháy, đã thêm làm mượt vị trí và giữ kết quả tối đa 350 ms sau lần nhận diện thực tế cuối; tracker được xóa khi phiên hoạt động thay đổi. Đã build, chạy 5 unit test và lint thành công; cài và mở bản sửa trên điện thoại. **Chờ người dùng thử lại để đánh giá hiệu quả thực tế.**
- Đã cài và mở APK trên điện thoại Android 16, model `2511FPC34G`; quyền camera đã được cấp và máy đã cài Google Play Services for AR.
- Một ảnh màn hình cho thấy AR đang tracking, phát hiện 2 mặt phẳng và bộ đếm hiển thị 3/8 thẻ. Chưa xác nhận vị trí hay độ ổn định của các thẻ vì chúng không hiển thị rõ trong ảnh.
- Người dùng xác nhận đã thử đặt thẻ AR sau hướng dẫn. Chưa có số liệu hoặc kiểm thử có hệ thống về độ ổn định khi di chuyển điện thoại.
- Chiếc cốc trong khung được gắn nhãn `cup` với confidence 75%. Đây là một lần quan sát, không phải kết quả đánh giá độ chính xác.
- Ở thời điểm chụp: thời gian AI 81 ms, 3,4 kết quả/giây và tuổi frame 276 ms; các số này là ảnh chụp tại một thời điểm, không phải benchmark tổng quát.
- Nhãn `laptop` và khung tương ứng bị phần giao diện che khuất một phần; cần kiểm tra và cải thiện bố cục hiển thị.
- Chưa thực hiện đầy đủ bộ thử 5 vật × 10 lần, kiểm tra di chuyển thẻ hoặc chạy liên tục 10 phút. Không đánh dấu nghiệm thu demo dựa trên một ảnh.

## Đã kiểm tra trên máy phát triển

- `build.ps1` chạy thành công: **assembleDebug + testDebugUnitTest + lintDebug**.
- **3 unit tests, 0 failures, 0 errors**: xoay 0/90/180/270 độ, crop preview và làm mượt không trộn lớp/không dùng cùng một kết quả cũ hai lần.
- Lint không có lỗi chặn build. Còn cảnh báo về target API 35, phiên bản thư viện được ghim, giao diện dọc, backup và chuỗi giao diện chưa tách toàn bộ thành tài nguyên dịch.
- Mô hình đóng gói có đủ các nhãn `bottle`, `cup`, `book`, `chair`, `laptop`; checksum nằm trong `THIRD_PARTY.md` và được kiểm tra bởi `build.ps1`.
- APK debug được tạo tại `app/build/outputs/apk/debug/app-debug.apk`, khoảng **29,66 MiB**.
- Có cách chạy build/test từ thư mục tiếng Việt trên Windows: PowerShell launcher dùng classpath tương đối; test worker dùng manifest classpath với URI mã hóa.

## Chưa được xác nhận

- Không có điện thoại trong danh sách `adb devices` tại thời điểm kiểm tra.
- **Chưa cài/chạy APK trên điện thoại hoặc emulator.** Chưa kiểm tra giao diện bằng màn hình thật.
- Chưa xác nhận ARCore tracking, hình camera, màu/rotation/YUV trên từng model máy, tốc độ nhận diện và độ ổn định anchor.
- Chưa có số liệu accuracy, FPS hiển thị, pin/nhiệt độ hoặc bài thử liên tục 10 phút. Thông số cấu hình không phải benchmark.
- Thẻ hiện tại là nhãn chiếu từ anchor 3D lên lớp vẽ Android; chưa có mesh 3D, depth occlusion, lưu anchor qua phiên hoặc tracking vật di chuyển.

## Bước kế tiếp

1. Kết nối điện thoại Android hỗ trợ ARCore, bật USB debugging và xác nhận quyền kết nối.
2. Cài APK và thực hiện checklist `DEVICE_TEST.md`, ưu tiên camera → đúng vị trí bounding box → đặt/xóa anchor → pause/resume.
3. Sửa theo kết quả máy thật rồi mới đánh dấu đạt mốc demo trong kế hoạch. Chưa chuyển sang làm slide/quiz.
