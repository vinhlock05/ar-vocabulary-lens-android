package vn.edu.se405.arvocabulary

import com.google.ar.core.TrackingFailureReason

/** Vietnamese status line telling the user what to do when ARCore is not tracking. */
fun trackingHint(reason: TrackingFailureReason): String = when (reason) {
    TrackingFailureReason.NONE -> "Đang định vị · lia máy chậm qua bàn"
    TrackingFailureReason.BAD_STATE -> "AR gặp lỗi nội bộ · thử mở lại ứng dụng"
    TrackingFailureReason.INSUFFICIENT_LIGHT -> "Thiếu sáng · bật đèn hoặc ra chỗ sáng hơn"
    TrackingFailureReason.EXCESSIVE_MOTION -> "Lia máy quá nhanh · di chuyển chậm lại"
    TrackingFailureReason.INSUFFICIENT_FEATURES -> "Cảnh quá trơn · hướng vào bề mặt có họa tiết"
    TrackingFailureReason.CAMERA_UNAVAILABLE -> "Camera đang bận · đóng ứng dụng khác dùng camera"
}
