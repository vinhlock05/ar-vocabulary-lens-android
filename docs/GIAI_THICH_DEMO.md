# Giải thích demo AR Vocabulary Lens

Tài liệu cho người đứng thuyết trình demo và chữa quiz. Mọi tên thư viện, import, hàm và số liệu thiết kế bên dưới đều lấy từ code thật trong `app/src/main/java/vn/edu/se405/arvocabulary/` và `app/build.gradle.kts`. Muốn đọc source theo từng file thì xem thêm [DOC_HIEU_SOURCE.md](DOC_HIEU_SOURCE.md).

| Cần trình bày được | Xem mục |
|---|---|
| Demo dùng thư viện nào, import gì, vì sao dùng | 1 |
| Các hàm nhóm viết làm gì | 2 |
| Dùng công nghệ gì để triển khai, ngôn ngữ gì, vì sao | 3 |
| Luồng chính của demo, giải thích theo thứ tự | 4 và 5 |
| Chữa quiz: đi từng câu, đọc và trả lời, giải thích khi có ý kiến | 10 |

---

## 0. Nói trong 30 giây

> Chĩa điện thoại vào mặt bàn có cái cốc. **ARCore** biết điện thoại đang ở đâu và tìm ra mặt bàn. Song song đó, một **mô hình AI nhỏ chạy ngay trên máy** nhìn ảnh camera và khoanh khung "cup". Khi mình chạm vào khung, app bắn một tia từ chỗ chân cốc xuống mặt bàn, tạo một **anchor** tại đó, rồi mỗi khung hình vẽ thẻ `cup /kʌp/ · cái cốc` đúng vào điểm ấy. Vì thẻ gắn vào **mặt bàn** chứ không gắn vào màn hình, mình đi vòng quanh thì thẻ vẫn đứng yên.

Ba ý cần nhấn: **AR biết vị trí** (ARCore), **AI biết đồ vật** (MediaPipe), **ghép 2D với 3D** (hit-test + anchor).

---

## 1. Thư viện: khai báo gì, import gì, vì sao dùng

### 1.1 Khai báo trong `app/build.gradle.kts`

App chỉ có **hai thư viện ngoài** khi chạy, cộng một thư viện để test:

```kotlin
dependencies {
    implementation("com.google.ar:core:1.56.0")                 // ARCore
    implementation("com.google.mediapipe:tasks-vision:0.10.32") // MediaPipe
    testImplementation("junit:junit:4.13.2")                    // JUnit (chỉ khi test)
}
```

Mô hình AI không phải thư viện mà là một file dữ liệu: `app/src/main/assets/efficientdet-lite0.tflite` (4,6 MB). Nguồn tải và mã kiểm tra SHA-256 của nó ghi trong `THIRD_PARTY.md`.

Mọi thứ còn lại (OpenGL, Canvas, camera2, luồng) là API có sẵn của Android, Java và Kotlin, không cần khai báo thêm.

### 1.2 Import gì và để làm gì

| Nhóm | Import (lớp chính) | Dùng ở | Để làm gì |
|---|---|---|---|
| **ARCore** | `com.google.ar.core.ArCoreApk` | MainActivity | Kiểm tra máy đã có Google Play Services for AR chưa, chưa có thì mời cài |
| | `Session`, `Config` | MainActivity, ArRenderer | Phiên AR và cấu hình: tìm mặt phẳng ngang, lấy nét tự động, lấy ảnh mới nhất |
| | `Frame`, `Camera`, `TrackingState` | ArRenderer | Trạng thái mỗi khung hình: ảnh, pose điện thoại, có đang tracking không |
| | `Plane`, `HitResult`, `Anchor` | ArRenderer | Mặt bàn, kết quả bắn tia, điểm neo giữ thẻ |
| | `Coordinates2d` | ArRenderer, CameraBackground | Đổi tọa độ giữa ảnh camera, màn hình và texture |
| | `TrackingFailureReason` | TrackingHint | Lý do mất tracking (thiếu sáng, lia nhanh…) để báo bằng tiếng Việt |
| | `exceptions.*` (5 lỗi `Unavailable…`, `CameraNotAvailableException`, `NotYetAvailableException`) | MainActivity, ArRenderer | Bắt lỗi máy không hỗ trợ, chưa cài ARCore, camera bận, ảnh chưa sẵn sàng |
| **MediaPipe** | `tasks.vision.objectdetector.ObjectDetector` | FrameDetector | Bộ nhận diện đồ vật, nạp file `.tflite` |
| | `tasks.core.BaseOptions`, `tasks.vision.core.RunningMode` | FrameDetector | Chỉ đường dẫn mô hình; chọn chế độ `LIVE_STREAM` (gọi xong trả về ngay, kết quả đến sau) |
| | `framework.image.BitmapImageBuilder`, `MPImage` | FrameDetector | Gói ảnh Android (`Bitmap`) thành kiểu ảnh MediaPipe đọc được |
| **Đồ họa Android** | `android.opengl.GLSurfaceView`, `GLES20`, `GLES11Ext`, `Matrix` | ArRenderer, CameraBackground, Hud | Vùng vẽ OpenGL, lệnh vẽ, texture camera (`GL_TEXTURE_EXTERNAL_OES`), nhân ma trận chiếu |
| | `javax.microedition.khronos.egl.EGLConfig`, `opengles.GL10` | ArRenderer | Bắt buộc vì nằm trong chữ ký các hàm của `GLSurfaceView.Renderer`; code không dùng trực tiếp |
| | `android.graphics.Canvas`, `Paint`, `RectF`, `Typeface`, `Color`, `Bitmap` | DetectionOverlay, PipelineStrip, FrameDetector | Vẽ khung xanh, thẻ vàng, chữ; tạo ảnh RGB cho AI |
| **Camera, phần cứng** | `android.hardware.camera2.CameraManager`, `CameraCharacteristics` | MainActivity | Đọc góc gắn cảm biến camera (thường 90°) để xoay ảnh cho đúng |
| | `android.media.Image` | FrameDetector | Ảnh YUV trên CPU mà ARCore đưa ra |
| | `android.os.BatteryManager`, `Intent`, `IntentFilter` | MainActivity | Đọc nhiệt độ pin để ghi log số đo |
| **Giao diện Android** | `android.app.Activity`, `android.view.View`, `MotionEvent`, `WindowInsets`, `widget.FrameLayout`, `LinearLayout`, `TextView`, `HorizontalScrollView`, `graphics.drawable.GradientDrawable`, `RippleDrawable` | MainActivity, Hud, DetectionOverlay, Theme | Màn hình chính, thanh trên/dưới, nút, nhận thao tác chạm. Viết bằng code, không dùng file XML layout |
| **Java: luồng** | `java.util.concurrent.Executors`, `atomic.AtomicBoolean`, `ConcurrentLinkedQueue` | FrameDetector, ArRenderer | Luồng riêng cho AI, cờ "AI đang bận", hàng đợi lệnh an toàn giữa các luồng |
| **Java: bộ nhớ** | `java.nio.ByteBuffer`, `ByteOrder`, `FloatBuffer` | FrameDetector, CameraBackground | Chép dữ liệu ảnh YUV; truyền tọa độ đỉnh cho OpenGL |
| **Khác** | `android.util.Log`, `android.os.SystemClock`, `java.util.Locale`, `kotlin.math.min`/`max` | nhiều file | Ghi log số đo, đo thời gian, định dạng số, phép toán |

### 1.3 Vì sao chọn các thư viện này

| Thành phần | Dùng để làm gì | Vì sao chọn |
|---|---|---|
| **ARCore 1.56.0** (Google) | Theo dõi vị trí điện thoại (6DoF), tìm mặt phẳng, hit-test, giữ anchor | Thư viện AR chính thức của Android. Đây chính là phần lý thuyết slide 07–10 |
| **MediaPipe Tasks Vision 0.10.32** (Google) | Chạy mô hình nhận diện đồ vật, trả về khung + nhãn + độ tin cậy | API gọn, có sẵn chế độ chạy liên tục (`LIVE_STREAM`), chạy trên máy. Không phải tự viết phần nạp mô hình và đọc kết quả |
| **EfficientDet-Lite0 int8** | Mô hình AI: ảnh vào 320×320, nhận ra 80 loại vật của bộ COCO | Nhỏ (4,6 MB), đủ nhanh cho điện thoại. App chỉ giữ 5 loại: `bottle, cup, book, chair, laptop` |
| **OpenGL ES 2.0** | Vẽ ảnh camera làm nền | ARCore đưa ảnh camera vào một texture GPU; vẽ bằng OpenGL là nhanh nhất |
| **Android Canvas** | Vẽ lớp phủ 2D: khung xanh, thẻ vàng, góc ngắm | Vẽ chữ tiếng Việt và hình đơn giản dễ hơn nhiều so với OpenGL |

Những thứ demo **không** dùng: không có máy chủ, không gọi API mạng, không có Unity/AR Foundation, không có Depth API, không có thư viện giao diện như Jetpack Compose. File [AndroidManifest.xml](../app/src/main/AndroidManifest.xml) chỉ xin đúng một quyền `CAMERA`, **không có quyền INTERNET**. Vì vậy câu "AI chạy trên máy, không cần mạng" là chắc chắn đúng: app không có cách nào gửi ảnh đi.

---

## 2. Các hàm nhóm viết làm gì

13 file Kotlin, khoảng 1.180 dòng. Liệt kê theo thứ tự nên đọc. Hàm in đậm là hàm chính, nên nắm trước.

### MainActivity.kt: vòng đời app và nối các phần

| Hàm | Làm gì |
|---|---|
| **`onCreate`** | Tạo giao diện (`Hud`), bộ nhận diện (`FrameDetector`), bộ vẽ AR (`ArRenderer`), rồi nối chúng bằng các callback. Gắn sự kiện chạm vào khung xanh |
| **`onResume`** | Chưa có quyền camera thì xin quyền; có rồi thì gọi `startAr` |
| **`startAr`** | Tạo hoặc lấy lại phiên ARCore, `resume()`, bật detector và vùng vẽ OpenGL. Bắt các lỗi máy không hỗ trợ, chưa cài ARCore, camera bận và báo bằng tiếng Việt |
| **`createSession`** | Gọi `ArCoreApk.requestInstall`, tạo `Session`, cấu hình tìm mặt phẳng ngang, lấy nét tự động, lấy ảnh mới nhất; đọc góc gắn cảm biến camera |
| **`placeAt`** | Khi chạm khung xanh: tính các điểm cần thử ở chân vật (`Box.placement`) rồi gửi lệnh đặt thẻ xuống renderer |
| `placeWord` | Chạm vào chip tên vật ở thanh dưới: tìm khung đang thấy của vật đó rồi gọi `placeAt` |
| `toggleManual` | Bật/tắt chế độ đặt thủ công (chạm lên mặt bàn ở bất kỳ đâu) |
| `clearCards` | Xóa hết thẻ |
| **`showDetections`** | Nhận kết quả AI trên luồng UI: đưa khung cho lớp phủ, đếm số kết quả, tính tuổi frame, cập nhật chip tên vật |
| **`onScene`** | Nhận trạng thái AR (khoảng 30 lần/giây): cập nhật giao diện; mỗi giây ghi một dòng log `ARVL_METRICS` |
| `batteryCelsius` | Đọc nhiệt độ pin |
| `onDetectorStatus` | Hiện trạng thái AI; nếu không tải được mô hình thì báo nổi bật |
| `onRequestPermissionsResult` | Người dùng cho quyền camera thì khởi động AR, từ chối thì báo cần quyền |
| **`onPause`**, `onDestroy` | Tạm dừng camera, AI, phiên AR khi rời app; giải phóng anchor, phiên và mô hình khi đóng app |

### ArRenderer.kt: vòng lặp AR trên luồng GL

| Hàm | Làm gì |
|---|---|
| **`onDrawFrame`** | Chạy mỗi khung hình: cập nhật ARCore, vẽ ảnh camera, xử lý lệnh đặt/xóa thẻ, gửi ảnh cho AI (≥ 150 ms một lần, khi AI rảnh), gửi trạng thái lên giao diện (khoảng 33 ms một lần) |
| **`planeHit`** | Bắn tia tại một điểm trên màn hình, chỉ nhận kết quả trên mặt phẳng ngang đang được theo dõi: ưu tiên điểm trong vùng bàn đã quét, nếu không có thì nhận điểm lố ra tối đa 10 cm (`nearPolygon`) |
| **`updatePending`**, **`tryPlace`** | Giữ lệnh đặt thẻ và thử lại ở mỗi khung hình trong 1,5 giây; đặt được thì báo "Đã neo", hết giờ thì báo "Chưa thấy mặt bàn" |
| **`anchorUnderObject`** | Đo bề rộng vật bằng 2 tia ở mép dưới trái, phải rồi neo thẻ ở tâm đáy vật thay vì mép trước |
| `dropLostAnchors` | Xóa anchor ARCore đã bỏ hẳn (`STOPPED`) và báo người dùng chạm lại |
| **`projectLabels`** | Chiếu vị trí 3D của từng anchor ra pixel trên màn hình, tính cỡ chữ thẻ theo khoảng cách |
| `place`, **`placeAtObject`**, `clear` | Được gọi từ luồng UI: chỉ bỏ lệnh vào hàng đợi, vì ARCore phải được gọi trên luồng GL |
| `releaseAnchors` | Bỏ theo dõi mọi anchor |
| `onSurfaceCreated`, `onSurfaceChanged` | Tạo texture camera khi vùng vẽ sẵn sàng; ghi lại kích thước màn hình |

### CameraBackground.kt: vẽ ảnh camera

| Hàm | Làm gì |
|---|---|
| **`create`** | Tạo texture kiểu `GL_TEXTURE_EXTERNAL_OES` cho ARCore đổ ảnh vào; biên dịch shader vẽ ảnh |
| **`draw`** | Hỏi ARCore cách cắt/xoay ảnh cho vừa màn hình (`transformCoordinates2d`), rồi vẽ ảnh phủ kín màn hình |
| `shader`, `buffer` | Biên dịch một shader; tạo bộ đệm tọa độ cho OpenGL |

### FrameDetector.kt: luồng AI

| Hàm | Làm gì |
|---|---|
| **`init`** (khối khởi tạo) | Trên luồng AI: tạo `ObjectDetector` với mô hình, chế độ `LIVE_STREAM`, ngưỡng 0,5, tối đa 5 kết quả, chỉ 5 loại vật. Khai báo `resultListener` nhận kết quả |
| **`reserve`**, `cancelReservation` | Giữ chỗ "AI đang bận" bằng `AtomicBoolean`; chỉ một ảnh được xử lý tại một thời điểm |
| **`submit`** | Nhận ảnh YUV từ ARCore, đổi sang bitmap, xoay thẳng, gọi `detectAsync`. Luôn đóng ảnh ARCore dù thành công hay lỗi |
| `resultListener` (trong `init`) | Đổi khung về tọa độ màn hình, làm mượt, gói thành `DetectionBatch` và gửi lên UI; bỏ kết quả thuộc phiên cũ |
| `setActive` | Bật/tắt nhận diện; tăng `generation` để bỏ kết quả cũ sau khi pause/resume |
| `yuvToBitmap`, `copyPlane` | Chép 3 kênh Y, U, V ra mảng (dùng lại mảng cũ để đỡ cấp phát), đổi sang ARGB, tạo `Bitmap` |
| `finishRequest`, `close` | Mở khóa "AI bận"; đóng mô hình và luồng khi thoát app |

### YuvConverter.kt

| Hàm | Làm gì |
|---|---|
| **`yuv420ToArgb`** | Đổi ảnh YUV_420_888 sang màu ARGB theo công thức BT.601, toàn số nguyên. Xử lý được cả hai cách xếp dữ liệu camera (I420 và NV21) qua `pixelStride` |

### Geometry.kt: dữ liệu chung và hình học

| Hàm / kiểu | Làm gì |
|---|---|
| `Box.contains`, `Box.iou`, `Box.blend` | Điểm có nằm trong khung không; độ chồng lấn giữa hai khung; trộn hai khung để làm mượt |
| **`Box.placement`** | 5 điểm thử để đặt thẻ (mép dưới khung, mặt bàn trước khung 24 dp, hơi lùi vào trong, mép dưới lệch trái, phải) và 2 điểm đo bề rộng vật |
| **`footprintCenter`** | Dời điểm ở mép trước chân vật vào tâm đáy: thêm nửa bề rộng theo hướng ra xa camera, tối đa 10 cm |
| `distanceOutsidePolygon` | Khoảng cách từ một điểm tới vùng bàn đã quét (0 nếu nằm trong) |
| **`ImageMapping.point`**, `ImageMapping.box` | Đổi một điểm / một khung từ ảnh đã xoay của AI sang tọa độ màn hình |
| **`DetectionStabilizer.update`**, `reset` | Ghép khung mới với khung cũ cùng nhãn, làm mượt, giữ khung tối đa 350 ms khi AI lỡ một lần |
| `smoothDetections` | Bản làm mượt cũ, không giữ khung qua các lần lỡ. Hiện chỉ còn được test gọi; app dùng `DetectionStabilizer` |
| `Detection`, `DetectionBatch`, `WorldLabel`, `SceneState` | Các gói dữ liệu chuyền giữa các luồng: một khung AI, một lần kết quả AI, một thẻ cần vẽ, trạng thái AR |

### DetectionOverlay.kt: lớp phủ 2D

| Hàm | Làm gì |
|---|---|
| **`onDraw`** | Vẽ góc ngắm, khung xanh còn mới (< 700 ms), các thẻ đã neo, vòng ngắm khi đặt thủ công; tự vẽ lại sau 100 ms |
| **`drawDetection`** | Vẽ một khung nhận diện: nền mờ, 4 góc mint, dấu "+" ở giữa, nhãn `cup 87%` |
| **`drawCard`** | Vẽ chấm vàng trên bàn, đường nối và thẻ (từ, phiên âm, nghĩa); không vẽ nếu điểm neo bị thanh trên/dưới che |
| **`onTouchEvent`** | Chạm vào khung nào thì báo về `MainActivity` để đặt thẻ; ở chế độ thủ công thì gửi tọa độ điểm chạm |
| `liveDetections`, `liveBoxFor` | Lấy các khung còn mới và đang tracking; tìm khung của một từ |
| `drawViewfinder`, `drawReticle`, `tag`, `corners`, `stroke`, `fill`, `clampSafe` | Các hàm vẽ phụ và giữ hình nằm trong vùng an toàn |

### Hud.kt, PipelineStrip.kt, Pipeline.kt, Theme.kt: giao diện trình chiếu

| Hàm | Làm gì |
|---|---|
| **`Hud.showScene`** | Cập nhật trạng thái AR, dải 4 bước, câu gợi ý bước tiếp theo và số thẻ |
| `Hud.notice`, `showWords`, `showMetrics`, `showStatus`, `showAiStatus`, `setManual` | Hiện thông báo 4 giây; chip tên vật đang thấy; số đo ⓘ CHI TIẾT; trạng thái; trạng thái AI; đổi nút chế độ thủ công |
| `Hud.topBar`, `bottomBar` (và khối `init`) | Dựng thanh trên/dưới bằng code; theo dõi chiều cao hai thanh để lớp phủ không vẽ đè lên |
| **`pipelineState`**, `PipelineState.nextStage` | Từ trạng thái AR tính 4 bước TRACKING → MẶT PHẲNG → NHẬN DIỆN → ANCHOR đã xong bước nào |
| **`nextStepHint`** | Câu hướng dẫn cho bước chưa xong, ví dụ "Chạm vào khung xanh để neo thẻ từ vựng." |
| `PipelineStrip.onDraw` | Vẽ dải 4 chấm và đường nối |
| `label`, `pillButton`, `wordChip`, `panelBackground`, `dotDrawable`, `dp` | Tạo chữ, nút, chip, nền bo góc theo cùng một bộ màu `Palette` |

### Vocabulary.kt, TrackingHint.kt

| Hàm | Làm gì |
|---|---|
| **`vocabularyFor`** | Tra từ: `cup` → `/kʌp/`, "cái cốc". Từ lạ thì trả về chính từ đó, không phiên âm |
| **`trackingHint`** | Đổi lý do mất tracking của ARCore thành câu tiếng Việt, ví dụ "Thiếu sáng · bật đèn hoặc ra chỗ sáng hơn" |

---

## 3. Công nghệ triển khai và ngôn ngữ

| Hạng mục | Nhóm dùng | Vì sao |
|---|---|---|
| **Ngôn ngữ** | **Kotlin 2.0.21** | Ngôn ngữ Google khuyến nghị cho Android. Gọn hơn Java (`data class`, lambda), chống lỗi `null` ngay khi biên dịch. ARCore và MediaPipe là thư viện Java nên gọi thẳng từ Kotlin, không cần cầu nối |
| **Nền tảng** | **Android native**, tối thiểu Android 8.0 (API 26), build cho API 35 | ARCore chỉ chạy trên Android 7.0 trở lên và máy được Google chứng nhận; demo chỉ cần một máy Android |
| **Kiến trúc CPU** | `arm64-v8a` (điện thoại thật), `x86_64` (máy ảo) | MediaPipe có phần lõi viết bằng C++; chỉ đóng gói 2 kiến trúc này cho APK nhẹ hơn |
| **Đồ họa** | OpenGL ES 2.0 + Android Canvas | OpenGL cho ảnh camera (nhanh, chạy trên GPU), Canvas cho chữ và khung (dễ viết) |
| **Build** | Gradle 8.13, Android Gradle Plugin 8.9.2, JDK 17 | Bộ build chuẩn của Android. Phiên bản được ghim cố định để build lại ra đúng kết quả |
| **Script build** | `build.ps1` (PowerShell) | Kiểm tra mã SHA-256 của mô hình và Gradle Wrapper, rồi chạy `assembleDebug` (ra APK), `testDebugUnitTest` (23 test), `lintDebug` (soát lỗi). Chạy được cả khi đường dẫn thư mục có dấu tiếng Việt |
| **Cài lên máy** | `adb install app-debug.apk` qua cáp USB | Không cần đưa lên Play Store |
| **Yêu cầu trên máy** | Google Play Services for AR | Manifest khai báo ARCore là bắt buộc; app tự mời cài nếu máy chưa có |
| **Kiểm thử** | JUnit 4 (23 test) + checklist trên máy thật | Test cho phần logic thuần (tọa độ, làm mượt, từ điển, câu báo lỗi, dải 4 bước, đổi YUV). Phần cần camera thật thì kiểm bằng checklist [DEVICE_TEST.md](DEVICE_TEST.md) |

Một chi tiết build hay bị hỏi: `androidResources { noCompress += "tflite" }`. Android mặc định nén file trong APK. MediaPipe cần đọc file mô hình trực tiếp từ APK, nên file `.tflite` phải để nguyên, không nén.

**Vì sao làm native Kotlin, không dùng công cụ khác:**

| Cách khác | Vì sao không chọn cho demo này |
|---|---|
| Unity + AR Foundation | Mạnh khi cần chạy cả Android lẫn iPhone và có đồ họa 3D phức tạp. Demo chỉ cần Android, và cần đưa ảnh camera của ARCore thẳng vào MediaPipe; qua Unity phải thêm một lớp cầu nối (slide 16) |
| Flutter / React Native | Phải dùng plugin AR của bên thứ ba, khó lấy ảnh camera CPU đồng bộ với pose ARCore |
| WebXR (trình duyệt) | Không cần cài app, nhưng khó chạy mô hình AI nhanh và ổn định trên trình duyệt điện thoại (slide 17) |

---

## 4. Vì sao nó chạy được: 6 ý theo thứ tự

### Ý 1 · ARCore biết điện thoại đang ở đâu

Mỗi khung hình, `session.update()` trả về một `Frame`. Trong đó `frame.camera` có **pose 6DoF** của điện thoại (vị trí x, y, z và hướng xoay). ARCore tính pose bằng VIO: bám các điểm đặc trưng trong ảnh camera, kết hợp với IMU. Đây đúng là slide 07.

Nếu ARCore mất dấu (thiếu sáng, lia nhanh, bề mặt trơn), `camera.trackingState` không còn là `TRACKING`. Khi đó app không đặt thẻ, không gửi ảnh cho AI, và hiện lý do bằng tiếng Việt qua `trackingHint`.

### Ý 2 · ARCore tìm ra mặt bàn

Phiên AR được cấu hình tìm **mặt phẳng ngang** ([MainActivity.kt#L162](../app/src/main/java/vn/edu/se405/arvocabulary/MainActivity.kt#L162)). Khi gom đủ điểm đặc trưng nằm cùng một độ cao, ARCore tạo một `Plane` loại `HORIZONTAL_UPWARD_FACING` (mặt hướng lên, như mặt bàn, sàn nhà). Vì vậy demo cần **bàn có vân hoặc khăn có hoa văn**: bàn trắng trơn ít điểm, rất lâu mới ra mặt phẳng (slide 08).

### Ý 3 · AI nhận ra đồ vật trong ảnh 2D

Khoảng 150 ms một lần, app lấy ảnh camera trên CPU và đưa cho EfficientDet-Lite0. Mô hình trả về danh sách khung chữ nhật trong ảnh, mỗi khung có nhãn (ví dụ `cup`) và điểm tin cậy. App chỉ giữ khung có điểm ≥ 0,5 và thuộc 5 loại vật.

Mô hình **không được nhóm huấn luyện lại**. Đây là mô hình có sẵn của Google, đã học trên bộ ảnh COCO. Vì vậy nó chỉ biết các loại vật có trong COCO, và nhận tốt nhất khi vật rõ ràng, đủ sáng.

### Ý 4 · Ghép khung 2D của AI với thế giới 3D của ARCore

Đây là ý quan trọng nhất của demo. Khung "cup" chỉ là hình chữ nhật trên màn hình, chưa có độ sâu. Muốn đặt thẻ **cạnh cái cốc trên mặt bàn thật**, app làm như sau:

1. Lấy điểm **ở mép dưới của khung**: đó là chỗ chân cốc chạm mặt bàn. Nếu điểm này hỏng thì thử lần lượt mặt bàn ngay trước khung (24 dp), điểm hơi lùi vào trong khung, rồi mép dưới lệch trái và lệch phải (`Box.placement`).
2. **Hit-test** tại điểm đó: bắn một tia từ camera qua điểm trên màn hình, tìm chỗ tia cắt mặt bàn. Kết quả là một vị trí 3D thật, nằm ở **mép trước** chân cốc.
3. **Dời vào tâm đáy cốc.** Bắn thêm 2 tia ở mép dưới bên trái và bên phải để đo bề rộng cốc trên mặt bàn (tính bằng mét). Sau đó dời điểm vào trong, theo hướng ra xa camera, thêm nửa bề rộng, tối đa 10 cm (`footprintCenter`).
4. **Tạo anchor** tại tâm đáy đó. ARCore sẽ giữ điểm này cố định trong không gian, và tự chỉnh lại khi hiểu cảnh tốt hơn.

Vì sao không bắn tia vào **giữa** khung? Vì giữa khung là thân cái cốc. Tia đi qua đó sẽ xuyên ra sau cốc và chạm mặt bàn ở **phía sau** cái cốc, nên thẻ bị đặt lùi ra sau. Chân cốc mới là chỗ cốc chạm bàn, nên điểm ở đó có độ sâu đúng.

Vì sao phải dời vào tâm đáy? Nếu neo ở mép trước, chấm vàng nằm **trước** cốc khi nhìn từ chỗ đặt. Đi vòng ra sau thì chấm đó lại nằm **sau** cốc, nên người xem thấy thẻ như "đổi chỗ" so với cái cốc, dù anchor không hề trôi. Neo ở tâm đáy thì nhìn từ phía nào thẻ cũng ở ngay dưới cốc.

### Ý 5 · Vẽ thẻ đúng chỗ ở mọi khung hình

Anchor là một điểm 3D. Mỗi khoảng 33 ms, app **chiếu** điểm đó lên màn hình bằng ma trận view và projection của camera, ra tọa độ pixel (x, y). Lớp phủ vẽ chấm vàng tại (x, y) và tấm thẻ phía trên. Điện thoại di chuyển thì ma trận view đổi, điểm chiếu ra đổi theo, nên trên màn hình thẻ "dịch đi" đúng cách để **ngoài đời nó đứng yên**.

Kích thước thẻ cũng tính theo khoảng cách: đứng xa thì thẻ nhỏ lại (xem mục 6.2).

### Ý 6 · Không bị giật vì AI chạy ở luồng riêng

Một khung hình hiển thị chỉ có khoảng 33 ms. Theo số đo nhanh ngày 28/11 (khoảng 10 giây, máy đang sạc), AI mất khoảng 85–95 ms. Nếu chạy AI chung luồng vẽ, camera sẽ giật. Vì vậy app có 3 luồng:

| Luồng | Làm gì | Nhịp |
|---|---|---|
| **GL** | Cập nhật ARCore, vẽ camera, hit-test, tạo anchor, chiếu anchor ra màn hình | Theo nhịp camera |
| **Worker AI** | Đổi ảnh YUV sang RGB, xoay ảnh, chạy MediaPipe | Tối đa 1 ảnh cùng lúc, ≥ 150 ms giữa hai lần gửi |
| **UI** | Vẽ khung xanh, thẻ vàng, thanh trạng thái, nhận thao tác chạm | Khi có dữ liệu mới |

Khi AI còn đang bận, khung hình mới **bị bỏ qua** chứ không xếp hàng chờ. Nhờ vậy khung xanh luôn ứng với ảnh gần đây, không bị trễ dồn.

---

## 5. Luồng chính của demo theo thứ tự: một lần chạm vào cái cốc

```mermaid
sequenceDiagram
    participant GL as Luồng GL (ArRenderer)
    participant AI as Worker AI (FrameDetector)
    participant UI as Luồng UI (Overlay, Hud)
    GL->>GL: session.update() → Frame, vẽ camera
    GL->>AI: acquireCameraImage() + ImageMapping (≥150 ms, AI rảnh)
    AI->>AI: YUV → ARGB, xoay thẳng, detectAsync
    AI->>UI: DetectionBatch (khung đã đổi sang tọa độ màn hình)
    UI->>UI: vẽ khung xanh "cup 87%"
    UI->>GL: người dùng chạm khung → placeAtObject(word, placement)
    GL->>GL: hit-test tại points (thử lại ≤ 1,5 s) → anchor ở tâm đáy vật
    GL->>UI: SceneState (vị trí thẻ đã chiếu ra màn hình)
    UI->>UI: vẽ chấm vàng + thẻ "cup /kʌp/ · cái cốc"
```

### Bước 1 · Mở app, tạo phiên AR

[MainActivity.kt · `createSession`](../app/src/main/java/vn/edu/se405/arvocabulary/MainActivity.kt#L155)

```kotlin
when (ArCoreApk.getInstance().requestInstall(this, !installRequested)) { ... }  // máy chưa có ARCore thì mời cài
val created = Session(this)
created.configure(Config(created).apply {
    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL   // chỉ tìm mặt phẳng ngang
    focusMode = Config.FocusMode.AUTO
    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE      // update() không chờ, trả ảnh mới nhất
})
```

- `requestInstall` kiểm tra "Google Play Services for AR". Manifest khai báo `com.google.ar.core = required`, nên app chỉ chạy trên máy hỗ trợ ARCore.
- `LATEST_CAMERA_IMAGE`: vòng vẽ không bị khóa để chờ camera, nên hình mượt hơn.
- Hàm cũng đọc `SENSOR_ORIENTATION` của camera (thường là 90°) để sau này xoay ảnh cho AI.

`startAr` gọi `session.resume()`, rồi bật detector và `GLSurfaceView`. `onPause` làm ngược lại. Quên `pause` thì camera bị giữ khi app chạy nền.

### Bước 2 · Mỗi khung hình trên luồng GL

[ArRenderer.kt · `onDrawFrame`](../app/src/main/java/vn/edu/se405/arvocabulary/ArRenderer.kt#L44)

```kotlin
current.setDisplayGeometry(rotation, width, height)   // cho ARCore biết kích thước, chiều màn hình
current.setCameraTextureName(background.textureId)    // ARCore đổ ảnh camera vào texture này
val frame = current.update()                          // pose camera, plane, ảnh mới
background.draw(frame)                                // vẽ ảnh camera làm nền
val tracking = frame.camera.trackingState == TrackingState.TRACKING
```

`CameraBackground` vẽ một hình chữ nhật phủ kín màn hình, lấy màu từ texture camera (`GL_TEXTURE_EXTERNAL_OES`). Chỗ đáng chú ý là `frame.transformCoordinates2d(...)`: ARCore tự tính cách cắt và xoay ảnh camera cho vừa màn hình, nên code không phải tự làm phép toán đó.

### Bước 3 · Gửi một ảnh cho AI

[ArRenderer.kt#L67–L81](../app/src/main/java/vn/edu/se405/arvocabulary/ArRenderer.kt#L67)

```kotlin
if (tracking && now - lastDetectionAt >= 150 && detector.reserve()) {
    val image = frame.acquireCameraImage()                       // ảnh YUV trên CPU
    val basis = FloatArray(6)
    frame.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS,
        floatArrayOf(0f,0f, image.width.toFloat(),0f, 0f,image.height.toFloat()),
        Coordinates2d.VIEW, basis)                               // 3 góc ảnh → tọa độ màn hình
    val imageRotation = (sensorOrientation - rotation*90 + 360) % 360
    detector.submit(image, ImageMapping(image.width, image.height, imageRotation, basis), now)
}
```

Ba điều kiện để gửi ảnh: **đang tracking**, **đã qua 150 ms**, và **AI đang rảnh**. `reserve()` dùng `AtomicBoolean.compareAndSet(false, true)` nên hai luồng không thể cùng chiếm.

Kèm theo ảnh là `ImageMapping`, gồm:

- **`basis`**: vị trí trên màn hình của 3 góc ảnh camera. Dùng nó để đổi khung của AI về tọa độ màn hình (mục 6.1).
- **`imageRotation`**: cảm biến camera thường gắn nằm ngang (90°). Cầm máy dọc thì ảnh thô bị nằm nghiêng, mà mô hình học trên ảnh đứng thẳng, nên phải xoay lại trước khi nhận diện.

Ảnh lấy bằng `acquireCameraImage()` **bắt buộc phải `close()`**. ARCore chỉ có vài ảnh CPU trong bể chứa, giữ mà không trả thì sau vài giây sẽ không lấy được ảnh mới. Vì vậy mọi nhánh lỗi đều đóng ảnh và hủy đặt chỗ.

### Bước 4 · Worker AI xử lý ảnh

[FrameDetector.kt · `submit`](../app/src/main/java/vn/edu/se405/arvocabulary/FrameDetector.kt#L78)

```kotlin
val bitmap = image.use { cameraImage -> yuvToBitmap(cameraImage) }   // use{} luôn đóng ảnh ARCore
val upright = /* xoay bitmap theo mapping.rotation */
detector!!.detectAsync(BitmapImageBuilder(upright).build(), capturedAt)
```

- **YUV → RGB** (`yuv420ToArgb`): camera trả ảnh dạng YUV_420_888, gồm 1 kênh sáng Y đủ độ phân giải và 2 kênh màu U, V ở một nửa độ phân giải. Mô hình cần RGB, nên code đổi từng pixel bằng công thức chuẩn BT.601, toàn số nguyên cho nhanh. Bản đầu đọc từng pixel từ `ByteBuffer` mất khoảng 170 ms. Bản hiện tại chép cả kênh ra mảng một lần, còn khoảng 20 ms (số đo nhanh 28/11). `YuvConverterTest` kiểm tra kết quả khớp từng pixel với cách tính cũ.
- **`detectAsync`** trả về ngay. Kết quả đến sau, qua `resultListener` khai báo trong `init` ([FrameDetector.kt#L30](../app/src/main/java/vn/edu/se405/arvocabulary/FrameDetector.kt#L30)):

```kotlin
.setRunningMode(RunningMode.LIVE_STREAM)
.setScoreThreshold(0.5f)          // bỏ khung có độ tin cậy < 50%
.setMaxResults(5)
.setCategoryAllowlist(listOf("bottle","cup","book","chair","laptop"))
```

Trong `resultListener`, mỗi khung được đổi về tọa độ màn hình bằng `request.mapping.box(...)`, làm mượt bằng `DetectionStabilizer`, gói thành `DetectionBatch` rồi gửi lên luồng UI. Cuối cùng `finishRequest()` mở khóa `busy` để nhận ảnh tiếp theo.

Biến **`generation`** tăng mỗi lần app pause/resume. Kết quả nào thuộc "đời" cũ thì bị bỏ, nên không có khung cũ hiện lên sau khi quay lại app.

### Bước 5 · Hiện khung xanh, người dùng chạm

`DetectionOverlay.drawDetection` vẽ khung với 4 góc ngắm màu mint, dấu "+" ở giữa (gợi ý có thể chạm) và nhãn `cup 87%`. Khung cũ hơn 700 ms thì không vẽ nữa.

```kotlin
override fun onTouchEvent(event: MotionEvent): Boolean {
    if (event.action == MotionEvent.ACTION_UP) {
        liveDetections()?.firstOrNull { it.box.contains(event.x, event.y) }
            ?.let { onPlaceAtObject?.invoke(it.word, it.box) }       // chạm trúng khung nào thì lấy khung đó
    }
    return true
}
```

[MainActivity.kt · `placeAt`](../app/src/main/java/vn/edu/se405/arvocabulary/MainActivity.kt#L64) tính các điểm cần thử bằng [`Box.placement`](../app/src/main/java/vn/edu/se405/arvocabulary/Geometry.kt#L24), rồi gửi lệnh xuống renderer:

```kotlin
renderer.placeAtObject(word, box.placement(dp(24f), hud.overlay.height.toFloat()))
```

`placement` trả về 5 điểm thử theo thứ tự ưu tiên (`front`), cùng 2 điểm ở mép dưới bên trái và bên phải để đo bề rộng vật. Lệnh đi qua một `ConcurrentLinkedQueue`, vì luồng UI không được gọi ARCore trực tiếp: mọi lệnh ARCore phải chạy trên luồng GL.

### Bước 6 · Hit-test và tạo anchor (luồng GL, thử lại tối đa 1,5 giây)

[ArRenderer.kt · `updatePending`, `tryPlace`, `anchorUnderObject`, `planeHit`](../app/src/main/java/vn/edu/se405/arvocabulary/ArRenderer.kt#L107)

```kotlin
// Mỗi khung hình: thử đặt lại các lệnh đang chờ, tối đa PLACE_RETRY_MS = 1500 ms
tracking && tryPlace(frame, item.command) -> "Đã neo 'cup' dưới vật · thẻ đứng yên trên mặt bàn"
now >= item.until                        -> "Chưa thấy mặt bàn dưới vật. Lia máy chậm quanh vật rồi chạm lại."
!item.announced                          -> "Đang tìm mặt bàn dưới vật · giữ máy và lia chậm"

private fun tryPlace(frame: Frame, command: Command.Place): Boolean {
    val hit = command.points.firstNotNullOfOrNull { (x, y) -> planeHit(frame, x, y) } ?: return false
    val anchor = command.placement?.let { anchorUnderObject(frame, hit, it) } ?: hit.createAnchor()
    anchors.filter { it.first == command.word }.forEach { it.second.detach() }  // mỗi từ chỉ 1 thẻ
    anchors.removeAll { it.first == command.word }
    if (anchors.size >= MAX_ANCHORS) anchors.removeAt(0).second.detach()        // tối đa 8 thẻ
    anchors.add(command.word to anchor)
    return true
}

private fun planeHit(frame: Frame, x: Float, y: Float): HitResult? {
    val hits = frame.hitTest(x, y).filter { /* plane ngang hướng lên, đang TRACKING */ }
    return hits.firstOrNull { (it.trackable as Plane).isPoseInPolygon(it.hitPose) }   // trong vùng đã quét
        ?: hits.firstOrNull { nearPolygon(it.trackable as Plane, it.hitPose) }        // hoặc lố ra ≤ 10 cm
}
```

- **Thử lại 1,5 giây.** Chỗ ngay dưới cái cốc thường là phần bàn ARCore thấy sau cùng, vì bị chính cái cốc che. Bản trước chỉ thử đúng một khung hình nên hay báo "chưa thấy mặt bàn". Bây giờ lệnh được giữ lại và thử ở mỗi khung hình. Trong lúc chờ, app báo "Đang tìm mặt bàn…".
- **Lề 10 cm.** `isPoseInPolygon` chỉ nhận điểm nằm trong phần bàn đã quét. Nếu không có điểm nào như vậy, app nhận thêm điểm lố ra ngoài mép vùng đã quét tối đa 10 cm (`distanceOutsidePolygon`). Mặt bàn phẳng nên phần nối dài ngắn này vẫn đúng độ cao. Giới hạn 10 cm để không đặt thẻ "giữa không trung" ngoài mép bàn.
- **Tâm đáy vật** (`anchorUnderObject`): bắn 2 tia ở mép dưới trái và phải, cả hai chỉ nhận đúng mặt phẳng vừa trúng, để đo bề rộng vật. Bề rộng hợp lý (2 cm–1 m) thì dời điểm vào tâm đáy bằng `footprintCenter`, rồi `plane.createAnchor(...)`. Đo không được thì giữ anchor ở mép trước như cũ.
- **Không có đặt ước lượng.** App không dùng Instant Placement, cũng không đoán khoảng cách cố định kiểu "0,6 m trước camera". Chỉ khi tia trúng mặt phẳng thật mới tạo anchor. Nhờ vậy thẻ không bị đặt sai độ sâu rồi trôi khi đi quanh.
- Chạm lại cùng một từ thì **thẻ dời sang chỗ mới**, không sinh thêm thẻ trùng. Anchor cũ được `detach()` để ARCore thôi theo dõi nó.
- **Mất tracking không làm mất thẻ.** Khi camera mất dấu, thẻ tạm ẩn và thanh trạng thái báo thêm "· thẻ vẫn được giữ". Tracking ổn lại thì thẻ hiện lại đúng chỗ cũ. Chỉ khi ARCore bỏ hẳn một anchor (`STOPPED`), app mới xóa nó và báo "Mất thẻ 'cup'. Chạm lại vật để neo lại." (`dropLostAnchors`).

### Bước 7 · Chiếu anchor ra màn hình và vẽ thẻ

[ArRenderer.kt · `projectLabels`](../app/src/main/java/vn/edu/se405/arvocabulary/ArRenderer.kt#L190) chạy khoảng 33 ms một lần, rồi gửi `SceneState` lên UI. `DetectionOverlay.drawCard` vẽ chấm vàng trên bàn, đường nối và tấm thẻ gồm từ, phiên âm và nghĩa (lấy từ `vocabularyFor`). Cùng lúc, `Hud.showScene` cập nhật dải 4 bước TRACKING → MẶT PHẲNG → NHẬN DIỆN → ANCHOR theo `pipelineState`, kèm câu gợi ý bước tiếp theo.

---

## 6. Ba phép toán nhỏ nên hiểu

### 6.1 Đổi khung của AI về tọa độ màn hình (`ImageMapping.point`)

AI trả khung theo pixel của **ảnh đã xoay** (ví dụ 480×640). Màn hình lại có kích thước khác, và ảnh camera hiển thị đã bị cắt cho vừa màn hình. Code đổi qua 2 bước ([Geometry.kt#L86](../app/src/main/java/vn/edu/se405/arvocabulary/Geometry.kt#L86)):

1. **Bỏ phép xoay**, đưa điểm về pixel của ảnh thô. Ví dụ với xoay 90°: `(x, y) → (y, height − x)`.
2. **Nội suy theo 3 góc**. Đặt `u = x / width`, `v = y / height` (từ 0 đến 1). Biết vị trí trên màn hình của góc trên-trái O, góc trên-phải A và góc dưới-trái B (chính là `basis` mà ARCore tính ở bước 3), thì:

```
điểm trên màn hình = O + u·(A − O) + v·(B − O)
```

Phép đổi từ ảnh sang màn hình chỉ gồm co giãn, cắt và xoay, tức là một phép biến đổi affine. Biết 3 điểm là đủ xác định nó. Code không cần tự biết ảnh bị cắt bao nhiêu, vì ARCore đã tính sẵn.

### 6.2 Chiếu anchor 3D ra pixel (`projectLabels`)

```
clip = Projection × View × (x, y, z, 1)          // tọa độ "clip" của điểm anchor
x_màn_hình = (clip.x / clip.w + 1) × width / 2
y_màn_hình = (1 − clip.y / clip.w) × height / 2  // trục y của màn hình hướng xuống
```

- `View`: đổi từ tọa độ thế giới sang tọa độ nhìn từ camera (phụ thuộc pose điện thoại).
- `Projection`: phối cảnh, xa thì nhỏ lại (phụ thuộc góc nhìn của camera).
- `clip.w` xấp xỉ khoảng cách từ camera tới điểm. Nếu `clip.w ≤ 0` thì điểm nằm sau lưng camera, nên không vẽ.
- Cỡ chữ của thẻ là `height × projection[5] × 0.035 / (2 × clip.w)`. Nói cách khác, đó là cỡ hiển thị của một vật cao **3,5 cm** đặt tại anchor. Vì vậy đi lại gần thì chữ to lên, lùi ra xa thì chữ nhỏ đi, như một tấm thẻ thật. Kết quả được giới hạn trong khoảng 15–26 dp cho dễ đọc.

### 6.3 Làm mượt khung (`DetectionStabilizer`)

Mô hình chạy trên từng ảnh riêng lẻ, nên khung hay rung, và thỉnh thoảng có một lần bị mất. Bộ làm mượt ([Geometry.kt#L128](../app/src/main/java/vn/edu/se405/arvocabulary/Geometry.kt#L128)) xử lý như sau:

- Ghép khung mới với khung cũ **cùng nhãn** có độ chồng lấn **IoU > 0,35**. IoU là diện tích phần giao chia cho diện tích phần hợp của hai khung.
- Trộn vị trí cũ và mới: vật di chuyển nhiều thì theo nhanh (trọng số 0,8), di chuyển ít thì trộn chậm hơn cho đỡ rung (0,45).
- Giữ khung thêm **tối đa 350 ms** nếu mô hình lỡ một lần, để khung không nhấp nháy.

---

## 7. Những gì demo không làm (nói thẳng khi bị hỏi)

| Giới hạn | Vì sao | Muốn làm thì cần |
|---|---|---|
| Chỉ 5 từ | Mô hình COCO có sẵn; nhóm chọn 5 vật dễ mang lên lớp | Đổi mô hình khác hoặc tự huấn luyện thêm lớp |
| Thẻ không chạy theo vật khi dời vật | Anchor gắn vào **mặt bàn**, ARCore không biết cái cốc là một vật riêng (slide 10) | Theo dõi chính vật đó qua từng khung hình rồi cập nhật anchor |
| Vật thật không che được thẻ | Thẻ được vẽ trên lớp 2D phủ lên trên cùng, không có thông tin chiều sâu | Depth API (chỉ có trên một phần máy) để che khuất |
| Thẻ là hình 2D luôn quay mặt về người xem | Vị trí gắn với thế giới 3D, nhưng hình vẽ bằng Canvas cho dễ đọc chữ | Vẽ thẻ thành vật thể 3D bằng OpenGL |
| Chỉ tìm mặt phẳng ngang | Đủ cho bài toán vật trên bàn | Bật thêm `VERTICAL` để đặt thẻ lên tường |
| Mới thử trên 1 máy Xiaomi | Thời gian có hạn | Chạy checklist [DEVICE_TEST.md](DEVICE_TEST.md) trên nhiều máy hơn |

---

## 8. Câu hỏi thường gặp về demo

| Câu hỏi | Trả lời |
|---|---|
| AI có cần mạng không? Có gửi ảnh lên server không? | Không. Mô hình nằm trong app, và app không có quyền INTERNET. Bật chế độ máy bay vẫn nhận diện được. |
| Nhóm có tự huấn luyện mô hình không? | Không. Nhóm dùng EfficientDet-Lite0 của Google, đã huấn luyện sẵn trên COCO. Phần nhóm tự làm là ghép kết quả AI với ARCore. |
| Khác gì Google Lens? | Lens nhận diện rồi hiện kết quả trên ảnh 2D. Demo này **neo kết quả vào không gian 3D**: đi vòng quanh bàn thì thẻ vẫn đứng đúng chỗ. |
| Sao không dùng Unity? | Xem bảng cuối mục 3: chỉ cần Android, và cần đưa ảnh camera của ARCore thẳng vào MediaPipe. |
| Sao không lấy ảnh bằng CameraX? | Camera đang do ARCore giữ. Ảnh cho AI phải lấy từ chính phiên ARCore thì tọa độ của nó mới khớp với pose và hit-test. |
| Sao 150 ms mới gửi một ảnh? | Bản thân AI đã mất khoảng 85–95 ms. Gửi dày hơn chỉ làm máy nóng và tốn pin, mà khung xanh cũng không mượt hơn bao nhiêu. |
| Thẻ có bị trôi không? | Khi tracking tốt thì đứng yên, vì thẻ được vẽ lại từ pose của anchor ở mỗi khung hình, không vẽ theo tọa độ màn hình. App chỉ neo khi tia trúng mặt phẳng thật và neo ở tâm đáy vật, nên đi vòng quanh thẻ vẫn ở dưới vật. Khi thiếu sáng hoặc lia nhanh thì có thể lệch vài cm, app báo lý do và giữ thẻ để hiện lại. |
| Độ chính xác nhận diện bao nhiêu? | Trả lời bằng kết quả cổng 4 trong [NGHIEM_THU_DEMO_CUOI.md](NGHIEM_THU_DEMO_CUOI.md) (5 vật × 10 lần). Chưa đo thì nói rõ là chưa đo. |
| Có test không? | Có 23 unit test cho phần logic không cần điện thoại. Phần chạy trên máy thật được kiểm bằng checklist. |

---

## 9. Lời nói khi demo trực tiếp (khoảng 3 phút)

| Thao tác | Trên màn hình | Câu nói, kèm phần code đứng sau |
|---|---|---|
| Mở app, lia chậm qua bàn | Dải sáng **TRACKING** rồi **MẶT PHẲNG**, có chữ "AR đang theo dõi · đã thấy mặt bàn" | "ARCore đang dùng camera và cảm biến để biết điện thoại ở đâu, và vừa tìm ra mặt bàn." (`session.update`, `Plane`) |
| Đưa cốc vào khung | Khung xanh `cup 87%`, dải sáng **NHẬN DIỆN** | "Mô hình AI chạy ngay trên máy, mỗi khoảng 150 ms nhìn một ảnh và khoanh vật nó nhận ra." (`FrameDetector`, MediaPipe) |
| Chạm vào khung | Thẻ `cup /kʌp/ · cái cốc` xuất hiện ở chân cốc, dải sáng **ANCHOR** | "App bắn tia từ chân cốc xuống mặt bàn, đo bề rộng cốc rồi neo thẻ ngay tâm đáy cốc." (hit-test, `createAnchor`) |
| Đi nửa vòng bàn | Thẻ đứng yên trên bàn | "Mỗi khung hình app chiếu lại điểm neo lên màn hình, nên ngoài đời thẻ đứng yên." (`projectLabels`) |
| Nhấc cốc đi chỗ khác | Thẻ vẫn ở chỗ cũ | "Thẻ gắn vào mặt bàn chứ không gắn vào cái cốc, đúng như slide 10." |
| Chạm cốc ở chỗ mới | Thẻ dời sang chỗ mới | "Chạm lại thì app xóa anchor cũ và neo anchor mới; mỗi từ chỉ có một thẻ." |

Nếu sau 30 giây demo vẫn không ổn (không ra mặt phẳng, phòng quá tối), chuyển sang video dự phòng theo cổng 7.

---

## 10. Chữa quiz: đi từng câu, đọc và trả lời

Quiz chạy chế độ Teacher led trên Wayground, 10 câu, mỗi câu 20 giây. Sau khi hết giờ mỗi câu, Wayground hiện đáp án đúng và tỉ lệ lớp chọn từng phương án. Cách mở phòng và gắn mã QR xem [QUIZ.md](../../seminar-slides/QUIZ.md).

**Mỗi câu làm 4 bước, khoảng 20–30 giây:**

1. **Đọc câu hỏi** to, rõ một lần khi câu hiện lên.
2. Hết giờ thì **đọc đáp án đúng bằng nội dung**, không đọc chữ A/B/C/D, vì đáp án được xáo trộn trên mỗi điện thoại.
3. **Giải thích một câu vì sao đúng** (cột "Vì sao đúng" bên dưới).
4. Nhìn tỉ lệ chọn. Nếu nhiều bạn chọn sai, hoặc có bạn giơ tay, thì hỏi: "Bạn nào chọn khác, cho mình nghe lý do?" rồi trả lời theo cột "Nếu có ý kiến khác". Nếu ý kiến có phần đúng, công nhận phần đúng trước rồi mới nói vì sao câu hỏi vẫn chọn đáp án kia. Nếu không chắc, nói thật: "Câu này nhóm sẽ kiểm tra lại và trả lời sau."

Không có ai ý kiến thì sang câu tiếp, đừng giảng thêm, để giữ đủ 6 phút.

| Câu | Đáp án đúng | Vì sao đúng (nói 1 câu) | Nếu có ý kiến khác |
|---|---|---|---|
| 1. AR khác VR ở điểm nào? | AR vẫn thấy cảnh thật, có thêm nội dung số | AR giữ cảnh thật và chồng nội dung số lên; VR thay hết bằng thế giới ảo | "Kính AR thì sao?": AR có thể dùng kính, nhưng không bắt buộc; điện thoại trong demo cũng là AR |
| 2. 6DoF nghĩa là gì? | 3 hướng dịch chuyển + 3 hướng xoay | DoF là bậc tự do: dịch x, y, z và xoay pitch, yaw, roll | "3DoF khác gì?": 3DoF chỉ biết xoay đầu (kính VR đời đầu), không biết bước tới lui; AR cần đủ 6 |
| 3. VIO kết hợp gì? | Camera và cảm biến quán tính (IMU) | Camera chính xác nhưng chậm, IMU nhanh nhưng sai số cộng dồn; ghép lại bù nhau | "GPS cũng dùng trong AR?": đúng, cho AR theo địa điểm (slide 13), nhưng GPS sai cả mét, không giữ được vật trên mặt bàn |
| 4. Bề mặt nào dễ tìm mặt phẳng nhất? | Mặt bàn gỗ có vân | ARCore cần nhiều điểm đặc trưng; vân gỗ cho nhiều điểm | "Máy có LiDAR thì phòng tối vẫn được?": LiDAR (iPhone Pro) có giúp, nhưng câu hỏi về ARCore trên điện thoại thường, chỉ dùng camera |
| 5. Hit-test làm gì? | Bắn tia từ điểm chạm để tìm điểm trên mặt phẳng | Điểm chạm chỉ là pixel 2D; tia cắt mặt phẳng cho ra vị trí 3D | "Nhận diện tên vật thì sao?": đó là việc của mô hình AI, hit-test không biết vật là gì |
| 6. Dời cốc thì thẻ thế nào? | Vẫn ở chỗ cũ trên bàn | Anchor gắn vào điểm trên mặt bàn, không gắn vào cái cốc | "Sao không làm thẻ chạy theo cốc?": phải theo dõi riêng cái cốc qua từng khung hình; demo chọn cách đơn giản và chạm lại để dời thẻ |
| 7. Hiện nội dung khi thấy đúng tấm flashcard? | Theo dõi ảnh tham chiếu (image tracking) | Ảnh đã biết trước thì đăng ký làm ảnh tham chiếu, biết cả vị trí lẫn hướng tấm thẻ | "Dùng AI nhận diện như demo được không?": AI chỉ biết "có một tấm thẻ", không biết thẻ nào và không cho hướng chính xác của tấm thẻ |
| 8. ARCore và ARKit của ai? | Google và Apple | ARCore của Google (Android), ARKit của Apple (iPhone) | Ai chọn "Apple và Google" là bị đảo thứ tự; Unity làm AR Foundation, bọc cả hai |
| 9. App báo "Thiếu sáng" thì làm gì? | Bật đèn hoặc ra chỗ sáng hơn | Thiếu sáng làm ảnh nhiễu, mất điểm đặc trưng; thêm sáng là sửa đúng nguyên nhân | "Lia chậm lại cũng được?": lia chậm giúp khi app báo "chuyển động quá nhanh"; với thiếu sáng thì cần thêm ánh sáng |
| 10. Nhận diện chạy ở đâu? | Ngay trên điện thoại, không cần mạng | Mô hình 4,6 MB nằm trong app, app không có quyền INTERNET | "ARCore có cần mạng không?": Google Play Services for AR phải cài sẵn trên máy; phần nhận diện của nhóm thì không gửi gì ra ngoài |

Phần giải thích đầy đủ hơn của từng câu (vì sao từng phương án sai) nằm trong [QUIZ.md](../../seminar-slides/QUIZ.md) và trong ghi chú của slide 23.
