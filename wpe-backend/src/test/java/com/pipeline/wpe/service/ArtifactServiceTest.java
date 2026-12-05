package com.pipeline.wpe.service;

import com.pipeline.wpe.common.enums.ArtifactType;
import com.pipeline.wpe.common.enums.ProjectRole;
import com.pipeline.wpe.common.enums.ProjectStatus;
import com.pipeline.wpe.dto.response.artifact.ArtifactResponse;
import com.pipeline.wpe.dto.request.artifact.CreateArtifactRequest;
import com.pipeline.wpe.dto.request.artifact.UpdateArtifactRequest;
import com.pipeline.wpe.entity.ArtifactEntity;
import com.pipeline.wpe.entity.ProjectEntity;
import com.pipeline.wpe.entity.ProjectMemberEntity;
import com.pipeline.wpe.exception.ConflictException;
import com.pipeline.wpe.exception.ForbiddenException;
import com.pipeline.wpe.repository.ArtifactRepository;
import com.pipeline.wpe.repository.ProjectMemberRepository;
import com.pipeline.wpe.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * C4: phân quyền kho tài nguyên. Owner, Manager, Collaborator được thêm/bật tắt kho; Viewer chỉ xem (403).
 * Xóa: người đăng hoặc Owner. type lạ → OTHER_LINK, không gửi type thì tự nhận diện theo URL.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ArtifactServiceTest {

    @Mock private ArtifactRepository artifactRepository;
    @Mock private ProjectAuthorizationService projectAuthorizationService;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;

    @Mock private com.pipeline.wpe.service.event.ProjectRealtimeNotifier projectRealtimeNotifier;

    @InjectMocks
    private ArtifactService artifactService;

    private static final Long PROJECT_ID = 1L;
    private static final Long OWNER = 2L;
    private static final Long COLLABORATOR = 3L;
    private static final Long VIEWER = 4L;
    private static final Long MANAGER = 5L;
    private static final Long OTHER_COLLABORATOR = 6L;

    @BeforeEach
    void setUp() {
        ProjectEntity project = ProjectEntity.builder().id(PROJECT_ID).ownerId(OWNER).name("Core Banking Pipeline").build();
        when(projectAuthorizationService.verifyProjectMemberOrOwner(any(), any())).thenReturn(project);
        when(projectAuthorizationService.getProjectOrThrow(PROJECT_ID)).thenReturn(project);
        member(OWNER, ProjectRole.OWNER);
        member(COLLABORATOR, ProjectRole.COLLABORATOR);
        member(VIEWER, ProjectRole.VIEWER);
        member(MANAGER, ProjectRole.MANAGER);
        member(OTHER_COLLABORATOR, ProjectRole.COLLABORATOR);
        when(artifactRepository.save(any(ArtifactEntity.class))).thenAnswer(i -> i.getArgument(0));
    }

    private void member(Long userId, ProjectRole role) {
        when(projectMemberRepository.findByProjectIdAndUserIdAndRemovedAtIsNull(PROJECT_ID, userId))
            .thenReturn(Optional.of(ProjectMemberEntity.builder().projectId(PROJECT_ID).userId(userId).role(role).build()));
    }

    private static CreateArtifactRequest link(String type) {
        return new CreateArtifactRequest("Figma màn hình đăng nhập", "https://www.figma.com/file/abc", type, null, null);
    }

    @Nested
    @DisplayName("Thêm link")
    class Create {

        @ParameterizedTest(name = "[{index}] user {0} được thêm")
        @CsvSource({"2", "3", "5"})
        @DisplayName("Owner, Collaborator, Manager thêm được; uploadedBy là người gọi")
        void writerRoles_canCreate(Long userId) {
            ArtifactResponse response = artifactService.createArtifact(PROJECT_ID, link(null), userId);

            assertThat(response.uploadedBy()).isEqualTo(userId);
            verify(artifactRepository).save(any(ArtifactEntity.class));
            verify(projectRealtimeNotifier).notifyProjectChanged(eq(PROJECT_ID), eq("ARTIFACTS"), eq("ARTIFACT_ADDED"), eq(userId), isNull(), any());
        }

        @Test
        @DisplayName("Viewer thêm link → 403, không lưu")
        void viewer_forbidden() {
            assertThatThrownBy(() -> artifactService.createArtifact(PROJECT_ID, link(null), VIEWER))
                .isInstanceOf(ForbiddenException.class);
            verify(artifactRepository, never()).save(any());
        }

        @Test
        @DisplayName("Không phải thành viên → 403 (từ verifyProjectMemberOrOwner), không lưu")
        void nonMember_forbidden() {
            when(projectAuthorizationService.verifyProjectMemberOrOwner(PROJECT_ID, 99L))
                .thenThrow(new ForbiddenException("ACCESS_DENIED", "You are not a member of this project."));

            assertThatThrownBy(() -> artifactService.createArtifact(PROJECT_ID, link(null), 99L))
                .isInstanceOf(ForbiddenException.class);
            verify(artifactRepository, never()).save(any());
        }

        @ParameterizedTest(name = "[{index}] type={0} → {1}")
        @CsvSource({"PR, PR", "figma, FIGMA", "khong-ton-tai, OTHER_LINK", "'', FIGMA"})
        @DisplayName("type hợp lệ giữ nguyên (không phân biệt hoa thường), type lạ → OTHER_LINK, rỗng → nhận diện theo URL")
        void typeResolution(String type, ArtifactType expected) {
            ArtifactResponse response = artifactService.createArtifact(PROJECT_ID, link(type), COLLABORATOR);

            assertThat(response.type()).isEqualTo(expected);
        }

        @Test
        @DisplayName("Không gửi type: nhận diện theo URL (figma.com → FIGMA)")
        void nullType_detectedFromUrl() {
            ArtifactResponse response = artifactService.createArtifact(PROJECT_ID, link(null), COLLABORATOR);

            assertThat(response.type()).isEqualTo(ArtifactType.FIGMA);
        }
    }

    @Nested
    @DisplayName("Dự án ARCHIVED chỉ đọc")
    class Archived {

        @BeforeEach
        void archive() {
            ProjectEntity archived = ProjectEntity.builder().id(PROJECT_ID).ownerId(OWNER).name("Core Banking Pipeline")
                .status(ProjectStatus.ARCHIVED).build();
            when(projectAuthorizationService.verifyProjectMemberOrOwner(any(), any())).thenReturn(archived);
            when(projectAuthorizationService.verifyProjectOwnerOrManager(any(), any())).thenReturn(archived);
            when(projectAuthorizationService.getProjectOrThrow(PROJECT_ID)).thenReturn(archived);
            ArtifactEntity existing = ArtifactEntity.builder().id(10L).projectId(PROJECT_ID).uploadedBy(OWNER)
                .name("Spec").url("https://docs.example.com/spec").type(ArtifactType.OTHER_LINK).build();
            when(artifactRepository.findById(10L)).thenReturn(Optional.of(existing));
        }

        @Test
        @DisplayName("Thêm, sửa, xóa, bật kho, ẩn hiện với khách → 409 PROJECT_ARCHIVED, không ghi gì")
        void allWrites_conflict() {
            assertThatThrownBy(() -> artifactService.createArtifact(PROJECT_ID, link(null), OWNER))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("errorCode", "PROJECT_ARCHIVED");
            assertThatThrownBy(() -> artifactService.updateArtifact(PROJECT_ID, 10L,
                    new UpdateArtifactRequest("Spec 2", "https://docs.example.com/spec2"), OWNER))
                .isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> artifactService.deleteArtifact(PROJECT_ID, 10L, OWNER))
                .isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> artifactService.toggleRepositoryVisibility(PROJECT_ID, 10L, false, OWNER))
                .isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> artifactService.toggleGuestVisibility(PROJECT_ID, 10L, false, OWNER))
                .isInstanceOf(ConflictException.class);

            verify(artifactRepository, never()).save(any());
            verify(artifactRepository, never()).delete(any());
        }

        @Test
        @DisplayName("Vẫn xem được danh sách artifact")
        void list_stillAllowed() {
            assertThatCode(() -> artifactService.getProjectArtifacts(PROJECT_ID, null, null, OWNER)).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("Xóa link")
    class Delete {

        private ArtifactEntity uploadedBy(Long userId) {
            ArtifactEntity artifact = ArtifactEntity.builder().id(7L).projectId(PROJECT_ID).uploadedBy(userId)
                .name("PR").type(ArtifactType.PR).url("https://github.com/org/repo/pull/42").build();
            when(artifactRepository.findById(7L)).thenReturn(Optional.of(artifact));
            return artifact;
        }

        @Test
        @DisplayName("Người đăng xóa được")
        void uploader_canDelete() {
            ArtifactEntity artifact = uploadedBy(COLLABORATOR);

            artifactService.deleteArtifact(PROJECT_ID, 7L, COLLABORATOR);

            verify(artifactRepository).delete(artifact);
            verify(projectRealtimeNotifier).notifyProjectChanged(eq(PROJECT_ID), eq("ARTIFACTS"), eq("ARTIFACT_REMOVED"), eq(COLLABORATOR), isNull(), any());
        }

        @Test
        @DisplayName("Owner xóa được link của người khác")
        void owner_canDelete() {
            ArtifactEntity artifact = uploadedBy(COLLABORATOR);

            artifactService.deleteArtifact(PROJECT_ID, 7L, OWNER);

            verify(artifactRepository).delete(artifact);
        }

        @Test
        @DisplayName("Collaborator khác xóa link không phải của mình → 403")
        void otherCollaborator_forbidden() {
            uploadedBy(COLLABORATOR);

            assertThatThrownBy(() -> artifactService.deleteArtifact(PROJECT_ID, 7L, OTHER_COLLABORATOR))
                .isInstanceOf(ForbiddenException.class);
            verify(artifactRepository, never()).delete(any());
        }

        @Test
        @DisplayName("Không có người gọi (null) → không được xóa, không còn bỏ qua kiểm quyền")
        void nullUser_forbidden() {
            uploadedBy(COLLABORATOR);

            assertThatThrownBy(() -> artifactService.deleteArtifact(PROJECT_ID, 7L, null))
                .isInstanceOf(ForbiddenException.class);
            verify(artifactRepository, never()).delete(any());
        }
    }

    @Nested
    @DisplayName("Sửa tên và link")
    class Update {

        private ArtifactEntity uploadedBy(Long userId) {
            ArtifactEntity artifact = ArtifactEntity.builder().id(7L).projectId(PROJECT_ID).uploadedBy(userId)
                .name("PR").type(ArtifactType.PR).url("https://github.com/org/repo/pull/42").build();
            when(artifactRepository.findById(7L)).thenReturn(Optional.of(artifact));
            return artifact;
        }

        @Test
        @DisplayName("Người đăng sửa được; đổi link thì nhận lại loại, cắt khoảng trắng, báo realtime")
        void uploader_canEdit_typeRedetected() {
            ArtifactEntity artifact = uploadedBy(COLLABORATOR);

            ArtifactResponse response = artifactService.updateArtifact(PROJECT_ID, 7L,
                new UpdateArtifactRequest("  Figma login ", " https://www.figma.com/file/xyz "), COLLABORATOR);

            assertThat(response.name()).isEqualTo("Figma login");
            assertThat(response.url()).isEqualTo("https://www.figma.com/file/xyz");
            assertThat(response.type()).isEqualTo(ArtifactType.FIGMA);
            assertThat(artifact.getName()).isEqualTo("Figma login");
            verify(projectRealtimeNotifier).notifyProjectChanged(eq(PROJECT_ID), eq("ARTIFACTS"), eq("ARTIFACT_UPDATED"), eq(COLLABORATOR), isNull(), any());
        }

        @Test
        @DisplayName("Chỉ đổi tên, giữ link → giữ loại cũ")
        void sameUrl_keepsType() {
            ArtifactEntity artifact = uploadedBy(COLLABORATOR);
            artifact.setType(ArtifactType.DOCS);

            ArtifactResponse response = artifactService.updateArtifact(PROJECT_ID, 7L,
                new UpdateArtifactRequest("Tên mới", "https://github.com/org/repo/pull/42"), COLLABORATOR);

            assertThat(response.type()).isEqualTo(ArtifactType.DOCS);
            assertThat(response.name()).isEqualTo("Tên mới");
        }

        @ParameterizedTest(name = "[{index}] user {0} sửa được link của người khác")
        @CsvSource({"2", "5"})
        @DisplayName("Owner và Manager sửa được link của người khác")
        void ownerAndManager_canEditOthers(Long userId) {
            uploadedBy(COLLABORATOR);

            assertThatCode(() -> artifactService.updateArtifact(PROJECT_ID, 7L,
                new UpdateArtifactRequest("Tên mới", "https://github.com/org/repo/pull/43"), userId))
                .doesNotThrowAnyException();
            verify(artifactRepository).save(any(ArtifactEntity.class));
        }

        @Test
        @DisplayName("Collaborator khác sửa link không phải của mình → 403, không lưu")
        void otherCollaborator_forbidden() {
            ArtifactEntity artifact = uploadedBy(COLLABORATOR);

            assertThatThrownBy(() -> artifactService.updateArtifact(PROJECT_ID, 7L,
                new UpdateArtifactRequest("Tên mới", "https://github.com/org/repo/pull/43"), OTHER_COLLABORATOR))
                .isInstanceOf(ForbiddenException.class);
            assertThat(artifact.getName()).isEqualTo("PR");
            verify(artifactRepository, never()).save(any());
        }

        @Test
        @DisplayName("Viewer kể cả là người đăng → 403, không lưu")
        void viewer_forbidden() {
            uploadedBy(VIEWER);

            assertThatThrownBy(() -> artifactService.updateArtifact(PROJECT_ID, 7L,
                new UpdateArtifactRequest("Tên mới", "https://github.com/org/repo/pull/43"), VIEWER))
                .isInstanceOf(ForbiddenException.class);
            verify(artifactRepository, never()).save(any());
        }

        @Test
        @DisplayName("Artifact thuộc project khác bị chặn, không lưu")
        void wrongProject_rejected() {
            ArtifactEntity foreign = ArtifactEntity.builder().id(7L).projectId(999L).uploadedBy(OWNER)
                .name("PR").type(ArtifactType.PR).url("https://github.com/org/repo/pull/42").build();
            when(artifactRepository.findById(7L)).thenReturn(Optional.of(foreign));

            assertThatThrownBy(() -> artifactService.updateArtifact(PROJECT_ID, 7L,
                new UpdateArtifactRequest("Tên mới", "https://github.com/org/repo/pull/43"), OWNER))
                .isInstanceOf(IllegalArgumentException.class);
            verify(artifactRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Bật/tắt hiển thị trong kho chung")
    class ToggleRepository {

        @Test
        @DisplayName("Viewer → 403, không lưu")
        void viewer_forbidden() {
            ArtifactEntity artifact = ArtifactEntity.builder().id(7L).projectId(PROJECT_ID).uploadedBy(COLLABORATOR)
                .name("PR").type(ArtifactType.PR).url("https://github.com/org/repo/pull/42").isInRepository(false).build();
            when(artifactRepository.findById(7L)).thenReturn(Optional.of(artifact));

            assertThatThrownBy(() -> artifactService.toggleRepositoryVisibility(PROJECT_ID, 7L, true, VIEWER))
                .isInstanceOf(ForbiddenException.class);
            verify(artifactRepository, never()).save(any());
        }

        @Test
        @DisplayName("Collaborator bật được")
        void collaborator_canToggle() {
            ArtifactEntity artifact = ArtifactEntity.builder().id(7L).projectId(PROJECT_ID).uploadedBy(COLLABORATOR)
                .name("PR").type(ArtifactType.PR).url("https://github.com/org/repo/pull/42").isInRepository(false).build();
            when(artifactRepository.findById(7L)).thenReturn(Optional.of(artifact));

            assertThatCode(() -> artifactService.toggleRepositoryVisibility(PROJECT_ID, 7L, true, COLLABORATOR))
                .doesNotThrowAnyException();
            assertThat(artifact.getIsInRepository()).isTrue();
            verify(projectRealtimeNotifier).notifyProjectChanged(eq(PROJECT_ID), eq("ARTIFACTS"), eq("ARTIFACT_UPDATED"), eq(COLLABORATOR), isNull(), any());
        }
    }

    @Nested
    @DisplayName("G2: Bật/tắt hiển thị artifact cho khách")
    class ToggleGuestVisibility {

        @Test
        @DisplayName("Owner/Manager ẩn/hiện được cho khách")
        void managerCanToggle() {
            ArtifactEntity artifact = ArtifactEntity.builder().id(7L).projectId(PROJECT_ID).uploadedBy(COLLABORATOR)
                .name("PR").type(ArtifactType.PR).url("https://github.com/org/repo/pull/42").isPublicForGuest(true).build();
            when(artifactRepository.findById(7L)).thenReturn(Optional.of(artifact));

            ArtifactResponse hidden = artifactService.toggleGuestVisibility(PROJECT_ID, 7L, false, MANAGER);
            assertThat(hidden.isPublicForGuest()).isFalse();
            assertThat(artifact.getIsPublicForGuest()).isFalse();

            ArtifactResponse shown = artifactService.toggleGuestVisibility(PROJECT_ID, 7L, true, MANAGER);
            assertThat(shown.isPublicForGuest()).isTrue();
            verify(projectAuthorizationService, org.mockito.Mockito.atLeastOnce()).verifyProjectOwnerOrManager(PROJECT_ID, MANAGER);
        }

        @Test
        @DisplayName("Collaborator và Viewer → 403, không lưu (chỉ owner/manager được ẩn minh chứng)")
        void collaboratorAndViewer_forbidden() {
            ArtifactEntity artifact = ArtifactEntity.builder().id(7L).projectId(PROJECT_ID).uploadedBy(COLLABORATOR)
                .name("PR").type(ArtifactType.PR).url("https://github.com/org/repo/pull/42").isPublicForGuest(true).build();
            when(artifactRepository.findById(7L)).thenReturn(Optional.of(artifact));
            when(projectAuthorizationService.verifyProjectOwnerOrManager(PROJECT_ID, COLLABORATOR))
                .thenThrow(new ForbiddenException("ACCESS_DENIED", "Only the project owner or a manager can do this."));
            when(projectAuthorizationService.verifyProjectOwnerOrManager(PROJECT_ID, VIEWER))
                .thenThrow(new ForbiddenException("ACCESS_DENIED", "Only the project owner or a manager can do this."));

            assertThatThrownBy(() -> artifactService.toggleGuestVisibility(PROJECT_ID, 7L, false, COLLABORATOR))
                .isInstanceOf(ForbiddenException.class);
            assertThatThrownBy(() -> artifactService.toggleGuestVisibility(PROJECT_ID, 7L, false, VIEWER))
                .isInstanceOf(ForbiddenException.class);
            assertThat(artifact.getIsPublicForGuest()).isTrue();
            verify(artifactRepository, never()).save(any());
        }

        @Test
        @DisplayName("Artifact thuộc project khác bị chặn, không lưu")
        void wrongProject_rejected() {
            ArtifactEntity foreignArtifact = ArtifactEntity.builder().id(7L).projectId(999L).uploadedBy(COLLABORATOR)
                .name("PR").type(ArtifactType.PR).url("https://github.com/org/repo/pull/42").isPublicForGuest(true).build();
            when(artifactRepository.findById(7L)).thenReturn(Optional.of(foreignArtifact));

            assertThatThrownBy(() -> artifactService.toggleGuestVisibility(PROJECT_ID, 7L, false, OWNER))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not belong to this project");
            verify(artifactRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Xem danh sách (giữ hành vi hiện có)")
    class ListArtifacts {

        @Test
        @DisplayName("Có nodeId: lấy theo task")
        void byNode() {
            artifactService.getProjectArtifacts(PROJECT_ID, 10L, null, VIEWER);
            verify(artifactRepository).findByProjectIdAndNodeIdOrderByCreatedAtDesc(PROJECT_ID, 10L);
        }

        @Test
        @DisplayName("inRepo=true: chỉ lấy kho chung")
        void repositoryOnly() {
            artifactService.getProjectArtifacts(PROJECT_ID, null, true, VIEWER);
            verify(artifactRepository).findByProjectIdAndIsInRepositoryTrueOrderByCreatedAtDesc(PROJECT_ID);
        }

        @Test
        @DisplayName("Không lọc: lấy tất cả; Viewer vẫn xem được")
        void all() {
            when(artifactRepository.findByProjectIdOrderByCreatedAtDesc(PROJECT_ID)).thenReturn(List.of());
            assertThat(artifactService.getProjectArtifacts(PROJECT_ID, null, null, VIEWER)).isEmpty();
        }

        @Test
        @DisplayName("Không có người gọi (null, ví dụ token rác) → 403, không đọc kho (lỗ hổng D báo ở #49)")
        void nullUser_forbidden() {
            assertThatThrownBy(() -> artifactService.getProjectArtifacts(PROJECT_ID, null, null, null))
                .isInstanceOf(ForbiddenException.class);
            verify(artifactRepository, never()).findByProjectIdOrderByCreatedAtDesc(any());
        }

        @Test
        @DisplayName("Không phải thành viên → 403, không đọc kho")
        void nonMember_forbidden() {
            when(projectAuthorizationService.verifyProjectMemberOrOwner(PROJECT_ID, 99L))
                .thenThrow(new ForbiddenException("ACCESS_DENIED", "You are not a member of this project."));

            assertThatThrownBy(() -> artifactService.getProjectArtifacts(PROJECT_ID, null, null, 99L))
                .isInstanceOf(ForbiddenException.class);
            verify(artifactRepository, never()).findByProjectIdOrderByCreatedAtDesc(any());
        }
    }

    @Nested
    @DisplayName("G17: lọc artifact trùng hoàn toàn")
    class Dedupe {

        private ArtifactEntity inRepo(Long id, String name, String url) {
            return ArtifactEntity.builder().id(id).projectId(PROJECT_ID).uploadedBy(OWNER).name(name)
                .type(ArtifactType.FIGMA).url(url).isInRepository(true).build();
        }

        @Test
        @DisplayName("Cùng tên + cùng link đã có trong kho → trả bản có sẵn, không lưu thêm")
        void identical_returnsExisting() {
            when(artifactRepository.findByProjectIdAndNameAndUrl(PROJECT_ID, "Figma màn hình đăng nhập", "https://www.figma.com/file/abc"))
                .thenReturn(List.of(inRepo(9L, "Figma màn hình đăng nhập", "https://www.figma.com/file/abc")));

            ArtifactResponse response = artifactService.createArtifact(PROJECT_ID,
                new CreateArtifactRequest("  Figma màn hình đăng nhập ", " https://www.figma.com/file/abc ", null, null, null), OWNER);

            assertThat(response.id()).isEqualTo(9L);
            verify(artifactRepository, never()).save(any());
        }

        @Test
        @DisplayName("Cùng link nhưng khác tên → vẫn thêm")
        void sameUrlDifferentName_created() {
            when(artifactRepository.findByProjectIdAndNameAndUrl(PROJECT_ID, "Figma màn hình đăng nhập", "https://www.figma.com/file/abc"))
                .thenReturn(List.of());

            artifactService.createArtifact(PROJECT_ID, link(null), OWNER);

            verify(artifactRepository).save(any(ArtifactEntity.class));
        }
    }
}
