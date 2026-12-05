package com.pipeline.wpe.dto.response.project;

/** Kết quả một thao tác trên lời mời (chấp nhận, từ chối, thu hồi). */
public record InvitationActionResponse(
    boolean success,
    String message,
    Long invitationId
) {
}
