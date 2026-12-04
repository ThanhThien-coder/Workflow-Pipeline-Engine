# Hạn chế và hướng phát triển (Backend)

Tài liệu này liệt kê những điểm của backend Spring Boot mà nhóm biết là chưa đạt mức một dự án doanh nghiệp lớn, lý do nhóm giữ nguyên ở phiên bản nộp, và hướng xử lý nếu phát triển tiếp.

Nhóm ưu tiên giữ hệ thống ổn định cho buổi nộp. Những thay đổi lớn (đổi cách ánh xạ entity, tách service, nâng phiên bản framework) có nguy cơ gây lỗi mà bộ test hiện tại chưa bắt hết, nên được đưa vào hướng phát triển.

## 1. Quyết định thiết kế có chủ đích

### 1.1. Entity tham chiếu nhau bằng id, không dùng `@ManyToOne` / `@OneToMany`

Các entity lưu khóa ngoại dạng giá trị, ví dụ `NodeEntity.projectId : Long`, thay vì giữ tham chiếu tới `ProjectEntity`.

**Lý do chọn:**

- Tránh lazy loading ngầm. Dự án tắt `spring.jpa.open-in-view`, nên truy cập quan hệ lazy ngoài transaction sẽ gây `LazyInitializationException`.
- Tránh lỗi N+1 query do duyệt quan hệ trong vòng lặp. Chỗ cần dữ liệu nhiều bảng thì nhóm nạp theo lô bằng query riêng, ví dụ `ProjectMemberRepository.findByProjectIdIn`, `NodeRepository.countByProjectIdsGroupByStatus`, `ArtifactRepository.findByNodeIdIn`.
- Tránh vòng lặp khi chuyển sang JSON. Ngoài ra API luôn trả DTO, không trả entity.
- Mỗi service tự quyết định nạp dữ liệu nào, ranh giới giữa các phần nghiệp vụ rõ ràng.

**Toàn vẹn dữ liệu vẫn được đảm bảo ở tầng database:** các migration Flyway khai báo 29 ràng buộc `REFERENCES`, nhiều ràng buộc có `ON DELETE CASCADE`.

**Đánh đổi:** không viết được truy vấn kiểu `node.getProject().getName()` hay `JOIN FETCH` theo quan hệ. Service phải tự nạp và ghép dữ liệu.

**Hướng phát triển:** ở những chỗ cần truy vấn nối, thêm quan hệ `@ManyToOne(fetch = LAZY)` chỉ để đọc (`insertable = false, updatable = false`), đặt cạnh cột id hiện có, để không phải sửa code đang chạy.

### 1.2. Mỗi API có hai đường dẫn `/api/v1/...` và `/api/...`

Frontend chỉ gọi `/api/v1`. Đường `/api` được giữ lại để tương thích với các bản gọi cũ trong lúc chuyển đổi.

**Hướng phát triển:** bỏ đường `/api`, chỉ giữ một phiên bản API.

## 2. Hạn chế đã biết

| Hạn chế | Ảnh hưởng | Hướng phát triển |
| :--- | :--- | :--- |
| Một số service lớn: `WorkflowGraphService` (874 dòng), `StateMachineService` (769), `UserProfileService` (760), `GuestGatewayService` (676) | Khó đọc, khó test riêng từng phần | Tách theo nghiệp vụ con, ví dụ tách quản lý phase, quản lý dây phụ thuộc và xuất bản pipeline ra khỏi `WorkflowGraphService` |
| Kiểm quyền chưa thống nhất: có chỗ kiểm ở controller, có chỗ kiểm trong service; `@PreAuthorize` mới dùng cho khu vực admin | Dễ sót kiểm quyền khi thêm API mới | Gom kiểm quyền dự án về service, hoặc dùng `@PreAuthorize` gọi bean kiểm quyền dự án |
| Cấu hình đọc bằng `@Value` ở 28 chỗ | Sai tên thuộc tính khó phát hiện | Gom vào các lớp `@ConfigurationProperties` có `@Validated` |
| Chuyển entity sang DTO theo 3 cách: MapStruct, hàm `fromEntity` trong DTO, hàm viết tay trong service | Không nhất quán | Thống nhất dùng MapStruct |
| 8 endpoint trả `Map<String, Object>` hoặc `ResponseEntity<?>` | Swagger không mô tả được cấu trúc response | Thay bằng DTO `record`. Riêng kết quả AI lưu dạng JSONB có cấu trúc linh hoạt nên giữ dạng `Map` |
| Thư mục DTO có hai kiểu chia: `dto/project`, `dto/artifact` gom request và response; các phần khác tách `dto/request/...`, `dto/response/...` | Khó tìm file | Thống nhất một kiểu chia |
| 58 chỗ báo lỗi đầu vào bằng `IllegalArgumentException` | Đều trả mã chung `BAD_REQUEST`, frontend không phân biệt được loại lỗi | Dùng `BadRequestException` với mã lỗi riêng |
| Hầu hết API danh sách chưa phân trang; mới có nhật ký admin dùng `Pageable` | Chậm khi dữ liệu lớn | Thêm `Pageable` cho danh sách dự án, thông báo, nhật ký hoạt động |
| Đăng nhập chưa giới hạn số lần thử (quên mật khẩu đã có thời gian chờ gửi lại) | Có thể bị dò mật khẩu | Thêm rate limiting, ví dụ Bucket4j theo IP và email |
| Health check tự viết, chưa dùng Spring Boot Actuator | Thiếu số liệu vận hành (metrics, readiness) | Dùng Actuator và Micrometer |
| Kết nối realtime (SSE) lưu trong RAM của từng instance | Chạy nhiều instance thì người dùng có thể không nhận được sự kiện phát ra từ instance khác | Phát sự kiện qua pub/sub dùng chung (Redis hoặc RabbitMQ fanout) |
| Bộ test gồm unit test và `@WebMvcTest`, chưa có test tích hợp với PostgreSQL thật | Lỗi trong câu query JPQL hoặc migration Flyway chưa được phát hiện tự động | Thêm `@DataJpaTest` dùng Testcontainers PostgreSQL, chạy đủ migration |
| CI chưa đo độ phủ test và chưa kiểm định dạng code | Chất lượng code phụ thuộc người review | Thêm JaCoCo và Checkstyle (hoặc Spotless) vào CI |
| Spring Boot 3.2.4 đã hết hạn hỗ trợ của bản miễn phí | Không còn bản vá bảo mật | Nâng lên bản Spring Boot 3.x mới nhất |
| Log viết bằng tiếng Việt, thông báo lỗi trả về bằng tiếng Anh | Không thống nhất; log tiếng Việt có thể vỡ dấu trên console Windows | Thống nhất viết log bằng tiếng Anh |

## 3. Thứ tự ưu tiên nếu phát triển tiếp

1. **Test tích hợp với PostgreSQL thật.** Làm trước tiên để các thay đổi lớn phía sau có lưới an toàn.
2. **Bảo mật:** giới hạn số lần đăng nhập, nâng phiên bản Spring Boot.
3. **Hợp đồng API:** phân trang, thay `Map` bằng DTO, mã lỗi riêng, bỏ đường `/api`.
4. **Cấu trúc code:** `@ConfigurationProperties`, thống nhất MapStruct và thư mục DTO, tách các service lớn, thống nhất kiểm quyền.
5. **Vận hành:** Actuator, pub/sub cho SSE khi cần chạy nhiều instance.
