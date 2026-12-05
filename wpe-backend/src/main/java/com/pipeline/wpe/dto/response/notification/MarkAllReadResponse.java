package com.pipeline.wpe.dto.response.notification;

/** Kết quả đánh dấu đã đọc tất cả thông báo: số thông báo vừa được chuyển sang đã đọc. */
public record MarkAllReadResponse(
    boolean success,
    int updatedCount
) {
}
