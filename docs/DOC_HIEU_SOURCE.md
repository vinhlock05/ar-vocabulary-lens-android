# Đọc hiểu source AR Vocabulary Lens

Tài liệu này giúp cả nhóm nắm được code demo trong khoảng 1–2 giờ, đủ để trả lời câu hỏi khi thuyết trình. Đọc theo thứ tự các mục. Tên hàm và tên file dưới đây đều có thật trong `app/src/main/java/vn/edu/se405/arvocabulary/`. Muốn hiểu demo theo kiểu "dùng gì, vì sao chạy, code đi thế nào" kèm lời nói khi demo, đọc [GIAI_THICH_DEMO.md](GIAI_THICH_DEMO.md) trước.

## 1. Bức tranh một trang

App có **3 luồng** chạy song song. Phần khó nhất của code là chuyền dữ liệu giữa các luồng mà không làm camera bị giật.

```mermaid
flowchart LR
    subgraph GL["Luồng GL (GLSurfaceView) · ~30 lần/giây"]
        A[session.update → Frame] --> B[Vẽ ảnh camera<br/>CameraBackground]
        A --> C[Xử lý lệnh đặt / xóa thẻ<br/>hit-test → anchor]
        A --> D[Chiếu anchor 3D → điểm 2D<br/>projectLabels]
    end
    subgraph AI["Luồng worker AI · tối đa 1 frame/lần"]
        E[YUV → bitmap<br/>yuv420ToArgb] --> F[Xoay ảnh thẳng đứng] --> G[MediaPipe ObjectDetector<br/>EfficientDet-Lite0]
    end
    subgraph UI["Luồng UI (main)"]
        H[Hud: thanh trên/dưới,<br/>dải 4 bước]
        I[DetectionOverlay: khung xanh,<br/>thẻ vàng]
    end
    A -- "acquireCameraImage (mỗi ≥150 ms, nếu AI rảnh)" --> E
    G -- "DetectionBatch (runOnUiThread)" --> I
    D -- "SceneState (runOnUiThread)" --> H
    I -- "chạm khung → placeAtObject" --> C
```

Màu trên màn hình mang nghĩa giống trên slide: **xanh mint** là những gì hệ thống *thấy* (tracking, khung nhận diện), **vàng amber** là nội dung đã *neo* (anchor, thẻ từ vựng).

## 2. Một frame đi qua hệ thống

1. **`ArRenderer.onDrawFrame`** (luồng GL) gọi `session.update()` và nhận về một `Frame`. Ảnh camera được vẽ lên nền bằng `CameraBackground.draw`.
2. Nếu đang tracking, đã qua ≥ 150 ms từ lần trước và `detector.reserve()` thành công (AI đang rảnh), renderer gọi `frame.acquireCameraImage()` để lấy ảnh YUV trên CPU. Đi kèm ảnh là một `ImageMapping`, cho biết cách đổi tọa độ ảnh sang tọa độ màn hình. Hai thứ này được giao cho `FrameDetector.submit`.
3. **`FrameDetector`** (luồng worker):
   - chép 3 plane Y, U, V ra mảng và chuyển sang ARGB bằng `yuv420ToArgb`;
   - xoay ảnh cho thẳng đứng;
   - gọi `detectAsync`. MediaPipe trả kết quả về `resultListener`.
4. Khung nhận diện (tọa độ trong ảnh đã xoay) được đổi về tọa độ màn hình bằng `ImageMapping.box`, làm mượt bằng `DetectionStabilizer`, rồi đóng gói thành `DetectionBatch` gửi lên luồng UI.
5. **`DetectionOverlay`** vẽ khung xanh. Khi người dùng chạm vào một khung, `MainActivity.placeAt` tính các điểm cần thử bằng `Box.placement`: mép dưới khung trước, rồi mặt bàn trước khung, điểm hơi lùi vào trong và hai bên; kèm 2 điểm đo bề rộng vật. Các điểm này được gửi xuống renderer bằng `placeAtObject`.
6. Renderer chạy **hit-test** tại từng điểm ở mỗi khung hình, thử lại tối đa 1,5 giây. Gặp mặt phẳng ngang hợp lệ (trong vùng đã quét, hoặc lố ra ≤ 10 cm) thì đo bề rộng vật và tạo anchor ở tâm đáy vật (`anchorUnderObject`), đo không được thì `hitResult.createAnchor()` tại mép trước.
7. Mỗi khoảng 33 ms, renderer chiếu vị trí các anchor ra màn hình (`projectLabels`) và gửi `SceneState` lên UI. `Hud.showScene` vẽ lại thẻ, dải 4 bước và gợi ý bước tiếp theo.

## 3. Thứ tự đọc file

| # | File | Vai trò | Hàm cần hiểu | Slide liên quan |
|---|---|---|---|---|
| 1 | `MainActivity.kt` | Vòng đời app, quyền camera, tạo `Session` ARCore, nối các thành phần, ghi log số đo | `startAr`, `createSession`, `placeAt`, `onScene`, `onPause` | 15 |
| 2 | `ArRenderer.kt` | Vòng lặp GL: cập nhật ARCore, hit-test, anchor, gửi frame cho AI | `onDrawFrame`, `planeHit`, `projectLabels` | 07–10 |
| 3 | `CameraBackground.kt` | Vẽ ảnh camera bằng OpenGL ES 2.0 (texture `GL_TEXTURE_EXTERNAL_OES`) | `create`, `draw` | — |
| 4 | `FrameDetector.kt` | Luồng AI: chuyển ảnh, chạy MediaPipe, bỏ kết quả cũ | `submit`, `reserve`, `setActive`, `yuvToBitmap` | 19 |
| 5 | `YuvConverter.kt` | Đổi YUV_420_888 sang ARGB trên mảng | `yuv420ToArgb` | 19 |
| 6 | `Geometry.kt` | Kiểu dữ liệu chung, đổi tọa độ ảnh sang màn hình, làm mượt khung, điểm đặt thẻ | `ImageMapping.point`, `DetectionStabilizer.update`, `Box.placement`, `footprintCenter` | 09 |
| 7 | `DetectionOverlay.kt` | Vẽ lớp phủ (góc ngắm, khung, thẻ), nhận thao tác chạm | `drawDetection`, `drawCard`, `onTouchEvent` | 10, 20 |
| 8 | `Hud.kt`, `Pipeline.kt`, `PipelineStrip.kt`, `Theme.kt` | Giao diện trình chiếu, dải 4 bước, câu gợi ý | `Hud.showScene`, `pipelineState`, `nextStepHint` | 06, 20 |
| 9 | `Vocabulary.kt`, `TrackingHint.kt` | Từ điển 5 từ, câu báo lỗi tracking tiếng Việt | `vocabularyFor`, `trackingHint` | 18 |
| 10 | `app/src/test/...` | 23 unit test | Đọc test để biết từng hàm *phải* làm gì | — |

## 4. Thư viện và khái niệm

### ARCore (`com.google.ar:core:1.56.0`)

| Khái niệm | Trong code | Ý nghĩa |
|---|---|---|
| `ArCoreApk.requestInstall` | `createSession` | Kiểm tra máy đã có Google Play Services for AR chưa, chưa có thì mời cài |
| `Session`, `Config` | `createSession` | Phiên AR. Cấu hình: tìm mặt phẳng **ngang**, lấy nét tự động, `LATEST_CAMERA_IMAGE` (`update()` trả ngay ảnh mới nhất, không chờ) |
| `Frame` | `onDrawFrame` | Ảnh chụp trạng thái tại một thời điểm: ảnh camera, pose camera, plane |
| `Camera.trackingState`, `trackingFailureReason` | `onDrawFrame`, `trackingHint` | ARCore có đang biết vị trí điện thoại không, và nếu không thì vì sao (thiếu sáng, lia nhanh, cảnh trơn…) |
| `Plane` (`HORIZONTAL_UPWARD_FACING`), `isPoseInPolygon` | `planeHit` | Mặt phẳng ngang hướng lên (mặt bàn, sàn); điểm phải nằm trong đa giác plane, hoặc lố ra tối đa 10 cm |
| `frame.hitTest(x, y)` → `HitResult` | `planeHit` | Bắn tia từ camera qua điểm (x, y) trên màn hình, trả các giao điểm |
| `Anchor` | `createAnchor`, `detach` | Một pose được ARCore giữ cố định trong không gian và chỉnh lại khi hiểu cảnh tốt hơn |
| `camera.getViewMatrix` / `getProjectionMatrix` | `projectLabels` | Chiếu điểm 3D của anchor ra tọa độ 2D trên màn hình |
| `frame.acquireCameraImage()` | `onDrawFrame` | Ảnh CPU dạng YUV_420_888 cho AI. **Bắt buộc `close()`** sau khi dùng, nếu không ARCore sẽ hết ảnh |
| `frame.transformCoordinates2d` | `CameraBackground.draw`, `onDrawFrame` | Đổi giữa các hệ tọa độ: ảnh, màn hình, texture. ARCore lo phần crop và xoay theo màn hình |

### MediaPipe Tasks Vision (`com.google.mediapipe:tasks-vision:0.10.32`)

- `ObjectDetector` chạy ở chế độ **`LIVE_STREAM`**: gọi `detectAsync(image, timestampMs)` xong là trả về ngay, kết quả đến sau qua `resultListener`. Timestamp phải tăng dần; code dùng thời điểm chụp frame, mỗi frame cách nhau ≥ 150 ms.
- Tùy chọn: `scoreThreshold = 0.5`, `maxResults = 5`, `categoryAllowlist` chỉ giữ 5 lớp `bottle, cup, book, chair, laptop`.
- Mô hình **EfficientDet-Lite0 int8**: đầu vào 320×320, nhãn COCO, đóng gói trong `assets/`. Checksum được ghi trong `THIRD_PARTY.md` và `build.ps1` kiểm tra mỗi lần build. Mô hình chạy hoàn toàn trên máy, tắt mạng vẫn nhận diện được.

### Android và OpenGL

- `GLSurfaceView.Renderer`: `onDrawFrame` chạy trên luồng GL riêng. Mọi lệnh gọi ARCore đều nằm ở đây.
- `View.onDraw` với `Canvas`: lớp phủ 2D (khung, thẻ) vẽ chồng lên ảnh camera.
- `runOnUiThread`: cách duy nhất để luồng GL và luồng AI cập nhật giao diện.
- `Executors.newSingleThreadExecutor` + `AtomicBoolean busy`: tại mỗi thời điểm chỉ có 1 frame được xử lý.

## 5. Các quyết định thiết kế (hay bị hỏi)

| Câu hỏi | Trả lời ngắn | Xem ở |
|---|---|---|
| Sao không dùng CameraX để lấy ảnh? | ARCore đã giữ camera. Ảnh cho AI phải lấy từ chính phiên ARCore (`acquireCameraImage`) thì tọa độ mới khớp với pose và hit-test | `onDrawFrame` |
| Sao AI chạy ở luồng riêng và bỏ frame khi bận? | AI mất ~85 ms, một frame hiển thị chỉ có 33 ms. Nếu chạy chung, camera sẽ giật. Đang bận thì `reserve()` trả `false` và frame đó bị bỏ qua | `FrameDetector.reserve` |
| `generation` để làm gì? | Mỗi lần pause/resume, số này tăng lên. Kết quả của frame thuộc "đời" cũ bị bỏ, không vẽ khung sai sau khi quay lại app | `setActive`, `resultListener` |
| Khung từ ảnh AI sang màn hình đổi thế nào? | Bỏ phép xoay trước, ra pixel ảnh gốc. Sau đó dùng 3 điểm góc (do ARCore biến đổi sẵn) để nội suy affine sang tọa độ màn hình | `ImageMapping.point` |
| Sao khung không nhấp nháy? | `DetectionStabilizer` nối khung cùng nhãn theo IoU > 0,35, làm mượt vị trí và giữ khung tối đa 350 ms khi model lỡ một lần | `Geometry.kt` |
| Sao thẻ không chạy theo cốc? | Anchor gắn với **mặt bàn**, không gắn với cốc. Muốn thẻ bám theo vật phải theo dõi chính vật đó, nằm ngoài phạm vi demo | Slide 10 |
| Sao không dùng Depth API? | Depth chỉ có trên một phần máy ARCore và tốn thêm xử lý. Nhóm ưu tiên chạy ổn định | Slide 11 |
| Tiền xử lý đã tăng tốc thế nào? | Trước: đọc từng pixel qua `ByteBuffer.get`, mất ~170 ms. Sau: chép mỗi plane ra mảng một lần rồi chuyển đổi, còn ~20 ms. Kết quả khớp từng pixel với bản cũ (có test) | `YuvConverterTest` |

## 6. Ý nghĩa các số đo (ⓘ CHI TIẾT và log `ARVL_METRICS`)

| Trường | Ý nghĩa |
|---|---|
| `ai_ms` | Từ lúc gọi `detectAsync` đến khi có kết quả |
| `prep_ms` | Chuyển YUV sang bitmap và xoay ảnh |
| `results_per_s` | Số lần nhận kết quả AI trong 1 giây vừa qua, kể cả lần không thấy vật nào |
| `frame_age_ms` | Từ lúc lấy frame đến lúc giao diện nhận kết quả. Không phải độ trễ từ cảm biến tới màn hình đo bằng thiết bị ngoài |
| `battery_c` | Nhiệt độ pin do Android báo |
| `tracking`, `planes`, `anchors` | Trạng thái ARCore tại giây đó |

## 7. Tự kiểm tra (làm trước buổi seminar)

1. Lần theo một lần chạm vào khung "cup": từ `DetectionOverlay.onTouchEvent` cho tới lúc `anchors.add` chạy. Mỗi bước nằm trên luồng nào?
2. Nếu bỏ `image.close()` trong `FrameDetector.submit` thì sau vài giây chuyện gì xảy ra?
3. Đặt máy nằm ngang thì code nào lo việc xoay ảnh cho đúng? (Gợi ý: `imageRotation` trong `onDrawFrame`.)
4. Vì sao `nextStage` trả `null` khi đã có anchor, dù vật đã ra khỏi khung? (Đọc test `PipelineTest`.)
5. Chạy `build.ps1`, sửa một số trong `DEMO_VOCABULARY`, rồi xem test nào báo lỗi.
