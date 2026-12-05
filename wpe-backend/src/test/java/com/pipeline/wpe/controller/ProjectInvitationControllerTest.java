package com.pipeline.wpe.controller;

import com.pipeline.wpe.security.CurrentUserProvider;
import com.pipeline.wpe.service.ProjectInvitationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Giữ đúng cấu trúc JSON {success, message, invitationId} của các thao tác trên lời mời. */
@WebMvcTest(ProjectInvitationController.class)
@AutoConfigureMockMvc(addFilters = false)
class ProjectInvitationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ProjectInvitationService projectInvitationService;

    @MockBean
    private CurrentUserProvider currentUserProvider;

    private static final Long USER_ID = 10L;
    private static final Long INVITATION_ID = 77L;

    @BeforeEach
    void setUp() {
        when(currentUserProvider.requireCurrentUserId()).thenReturn(USER_ID);
    }

    @Test
    @DisplayName("POST /api/v1/invitations/{id}/accept - 200, trả success, message, invitationId dạng số")
    void acceptInvitation_returnsActionResponse() throws Exception {
        mockMvc.perform(post("/api/v1/invitations/{id}/accept", INVITATION_ID))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.message").value("You have joined the project."))
            .andExpect(jsonPath("$.invitationId").value(77));

        verify(projectInvitationService).acceptInvitation(INVITATION_ID, USER_ID);
    }

    @Test
    @DisplayName("POST /api/v1/invitations/{id}/reject - 200, trả success, message, invitationId")
    void rejectInvitation_returnsActionResponse() throws Exception {
        mockMvc.perform(post("/api/v1/invitations/{id}/reject", INVITATION_ID))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.message").value("The invitation has been declined."))
            .andExpect(jsonPath("$.invitationId").value(77));

        verify(projectInvitationService).rejectInvitation(INVITATION_ID, USER_ID);
    }

    @Test
    @DisplayName("POST /api/v1/invitations/{id}/revoke - 200, trả success, message, invitationId")
    void revokeInvitation_returnsActionResponse() throws Exception {
        mockMvc.perform(post("/api/v1/invitations/{id}/revoke", INVITATION_ID))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.message").value("The invitation has been revoked."))
            .andExpect(jsonPath("$.invitationId").value(77));

        verify(projectInvitationService).revokeInvitation(INVITATION_ID, USER_ID);
    }
}
