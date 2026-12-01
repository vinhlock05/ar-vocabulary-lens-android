# Nghiệm thu bản demo cuối — AR Vocabulary Lens

**Bản demo cuối** là một commit có tag `demo-final` mà **mọi cổng dưới đây đều đạt trên đúng chiếc điện thoại sẽ mang lên lớp**. Sau khi gắn tag thì không sửa code nữa. Nếu buộc phải sửa lỗi chặn, chạy lại cổng 0, 2 và 5 rồi gắn tag lại.

Điền cột "Kết quả" bằng số thật. Ô nào chưa làm thì để trống, không ghi "đạt" theo cảm giác.

| | |
|---|---|
| Máy thử | Xiaomi `2511FPC34G` · Android 16 · Google Play Services for AR 1.57 |
| Người thử / ngày | |
| Commit / tag | |
| SHA-256 APK | |

---

## Cổng 0 — Build sạch và đóng băng code

| Việc | Lệnh / cách làm | Đạt khi | Kết quả |
|---|---|---|---|
| Build + test + lint | `powershell -ExecutionPolicy Bypass -File build.ps1` | `BUILD SUCCESSFUL`, 15/15 test pass | |
| Không còn file chưa commit | `git status --short` | Trống | |
| Gắn tag | `git tag demo-final` | Tag trỏ đúng commit vừa build | |
| Lưu APK + checksum | Chép `app-debug.apk` vào `release/`, ghi SHA-256 ở bảng trên | Có file và checksum | |

## Cổng 1 — Cài sạch

| Việc | Đạt khi | Kết quả |
|---|---|---|
| `adb uninstall vn.edu.se405.arvocabulary` rồi cài lại APK ở `release/` | Mở được, hỏi quyền camera | |
| Từ chối quyền camera | Báo rõ cần quyền, không crash | |
| Cấp lại quyền trong Cài đặt rồi quay lại | Camera và AR chạy | |
| Bật chế độ máy bay | Nhận diện vẫn chạy (AI chạy trên máy) | |

## Cổng 2 — Kịch bản demo, 3 lần liên tiếp không lỗi

Làm đúng kịch bản sẽ trình bày, trên đúng bàn và vật mang lên lớp. Phải đạt cả 3 lần liên tiếp; hỏng 1 lần thì đếm lại từ đầu.

| Bước | Dải 4 bước phải hiện | Lần 1 | Lần 2 | Lần 3 |
|---|---|---|---|---|
| Mở app, lia bàn | TRACKING → MẶT PHẲNG sáng trong ≤ 10 giây | | | |
| Đưa cốc vào | Khung xanh `cup xx%`, NHẬN DIỆN sáng | | | |
| Chạm khung | Thẻ `cup /kʌp/ · cái cốc` neo trước cốc, ANCHOR sáng | | | |
| Đi nửa vòng bàn | Thẻ đứng yên trên bàn | | | |
| Nhấc cốc đi | Thẻ vẫn ở chỗ cũ (khớp slide 10) | | | |
| Chạm cốc ở chỗ mới | Thẻ dời sang chỗ mới, không có thẻ trùng | | | |
| Mở "ⓘ CHI TIẾT" | Hiện AI / tiền xử lý / kết quả mỗi giây / tuổi frame | | | |

## Cổng 3 — Checklist thiết bị

Chạy đủ 17 bước trong [DEVICE_TEST.md](DEVICE_TEST.md). Bước nào không đạt phải ghi rõ hiện tượng.

## Cổng 4 — Độ ổn định nhận diện (5 vật × 10 lần)

Mỗi lần: đưa vật ra khỏi khung, rồi đưa vào lại. **Đạt** khi đúng nhãn trong ≤ 1 giây và giữ nhãn ≥ 0,5 giây.

| Vật | Số lần đạt / 10 | Ghi chú (ánh sáng, khoảng cách) |
|---|---|---|
| cup | | |
| bottle | | |
| book | | |
| chair | | |
| laptop | | |

Ngưỡng nội bộ là ≥ 8/10. **Lên lớp chỉ demo những vật đạt ngưỡng.** Vật nào không đạt thì không đưa vào kịch bản.

## Cổng 5 — Chạy liên tục 10 phút (đo bằng script)

Mở app hướng vào bàn có vật, giữ màn hình sáng, rồi chạy:

```powershell
powershell -ExecutionPolicy Bypass -File tools\record_metrics.ps1 -Minutes 10
```

Script lưu CSV vào `docs/metrics/` và in ra trung vị, p95, nhiệt độ pin đầu–cuối và có crash hay không.

| Chỉ số | Ngưỡng đề xuất | Kết quả |
|---|---|---|
| Crash / treo | Không có | |
| `results_per_s` trung vị | ≥ 4 | |
| `frame_age_ms` p95 | ≤ 300 ms | |
| `ai_ms` / `prep_ms` trung vị | Ghi lại để trả lời khi được hỏi | |
| Nhiệt độ pin đầu → cuối | Ghi lại; nếu > 45 °C thì demo khi máy không cắm sạc | |
| Mẫu `tracking=false` | Ghi lại tỉ lệ | |

Các ngưỡng trên là đề xuất nội bộ của nhóm, không phải chuẩn công nghiệp. Số đo nhanh ngày 28/11 (khoảng 10 giây, máy đang sạc) để tham khảo: AI ~85–95 ms, tiền xử lý ~20 ms, ~6 kết quả/giây, tuổi frame ~115–130 ms.

## Cổng 6 — Điều kiện phòng học

| Việc | Kết quả |
|---|---|
| Thử ở chỗ có ánh sáng giống phòng học (hoặc tại phòng học nếu được) | |
| Chiếu màn hình điện thoại lên máy chiếu (`scrcpy` qua cáp) và kiểm tra độ trễ hình | |
| Khăn trải bàn có hoa văn + cốc + chai đã thử ở cổng 4 | |
| Tắt thông báo (Không làm phiền), độ sáng màn hình tối đa, pin ≥ 80% | |

## Cổng 7 — Phương án dự phòng

| Việc | Kết quả |
|---|---|
| Video 60–90 giây quay đúng kịch bản cổng 2 (`adb shell screenrecord`) | |
| 2–3 ảnh chụp màn hình đúng kịch bản (thay ảnh trên slide 21 nếu đẹp hơn) | |
| Video và ảnh lưu trên laptop trình chiếu, mở thử được | |

---

**Kết luận:** bản `demo-final` đạt cả 8 cổng thì là bản demo cuối. Nếu cổng 4 hoặc cổng 5 không đạt thì chưa gắn tag: ghi lại hiện tượng và số đo, rồi quyết định sửa hay thu hẹp kịch bản.
