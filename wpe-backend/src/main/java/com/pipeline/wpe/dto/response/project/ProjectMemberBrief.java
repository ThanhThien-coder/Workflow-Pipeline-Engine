package com.pipeline.wpe.dto.response.project;

/** Thông tin ngắn của một thành viên dự án để hiện ảnh đại diện trên thẻ dự án. */
public record ProjectMemberBrief(String id, String displayName, String avatarUrl) {
}
