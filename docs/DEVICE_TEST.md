# Kiểm thử trên Android thật

**Chưa đánh dấu đạt nếu chưa thực hiện trên thiết bị.** Ghi người test, ngày, model điện thoại, Android, phiên bản Google Play Services for AR, phiên bản APK và điều kiện ánh sáng.

| Bước | Kết quả cần thấy | Thực tế |
|---|---|---|
| Cài APK và mở app | Không crash; giải thích yêu cầu ARCore nếu không tương thích | Chưa thử |
| Từ chối quyền camera | Thông báo rõ; không crash | Chưa thử |
| Cấp lại quyền trong Settings | Quay lại app có thể khởi động camera | Chưa thử |
| Quét bàn đủ sáng | AR chuyển sang tracking và tìm được mặt phẳng | Chưa thử |
| Lần lượt đưa 5 loại vật | Tên đúng và khung khớp vật, không cần chụp | Chưa thử |
| Vật trái/phải/trên/dưới ảnh | Khung không bị lật hoặc lệch crop | Chưa thử |
| Hai vật cùng loại | Hai khung được xử lý hợp lý; không nhầm làm mượt quá mức | Chưa thử |
| Đưa vật khỏi camera | Nhãn xanh biến mất, không lưu kết quả cũ vô hạn | Chưa thử |
| Chọn từ và đặt trên bàn | Có nhãn AR vàng tại vị trí neo | Chưa thử |
| Chạm vùng chưa có mặt phẳng | Có hướng dẫn; không tạo anchor tùy tiện | Chưa thử |
| Đi quanh bàn | Nhãn AR theo vị trí neo; không cố định vào màn hình | Chưa thử |
| Cầm vật di chuyển | Nhãn AR vẫn ở vị trí bàn đã đặt | Chưa thử |
| Đặt hơn 8 thẻ, xóa thẻ | Giới hạn 8; thẻ cũ được detach; xóa hết thành công | Chưa thử |
| Che camera rồi mở lại | Mất tracking không vẽ nhãn AR sai; phục hồi khi định vị lại | Chưa thử |
| Home/quay lại, khóa/mở màn hình | Camera/AI phục hồi; không kẹt inference | Chưa thử |
| Chạy liên tục 10 phút | Không crash; ghi hiện tượng nóng/giảm tốc | Chưa thử |
| Tắt mạng sau cài đặt đầy đủ | Nhận diện vẫn chạy trên máy | Chưa thử |

## Bộ thử nhận diện

5 loại vật × 10 lần. Mỗi lần đưa vật ra ngoài khung rồi đưa lại; ghi nhãn đúng/sai/bỏ sót và thời gian nhãn ổn định. Mục tiêu nội bộ theo kế hoạch: tối thiểu 8/10 lần mỗi loại có nhãn đúng ổn định trong 1 giây, giữ ít nhất 0,5 giây. Đây là mục tiêu chưa được đo, không phải kết quả đã đạt.

## Ý nghĩa thông số

- **AI ms:** từ lúc gọi MediaPipe đến nhận callback; chưa gồm chuyển YUV và xoay bitmap.
- **Kết quả/s:** số callback nhận diện trong cửa sổ đo, kể cả kết quả không có vật.
- **Tuổi frame:** từ lúc app lấy frame đến khi giao diện nhận kết quả; không phải độ trễ sensor-to-display được đo bằng thiết bị ngoài.
- Bản đầu chưa đo FPS hiển thị hay năng lượng tiêu thụ. Không dùng Kết quả/s để thay thế FPS camera.

Lưu video/screenshot lỗi cùng các bước tái hiện và thông số trước khi điều chỉnh mô hình hoặc ngưỡng.
