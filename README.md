# Workflow Pipeline Engine (WPE)

> **Hệ thống điều phối quy trình công việc thông minh theo mô hình Đồ thị có hướng không chu trình (DAG), State Machine 5 trạng thái với Cổng kiểm duyệt nghiêm ngặt (Strict Review Gate) và Trợ lý Chẩn đoán AI Gemini.**

---

## 🚀 Tính Năng Nổi Bật (Core Highlights)

- 🔄 **Workflow State Machine**: 5 trạng thái (`LOCKED` ➔ `TODO` ➔ `IN_PROGRESS` ➔ `REVIEW` ➔ `DONE`) với cơ chế **Strict Review Gate** (chỉ Chủ dự án `OWNER` hoặc Quản lý `MANAGER` được phê duyệt/từ chối bài nộp).
- 🕸️ **DAG Engine & Kahn Algorithm**: Tự động phát hiện chu trình (Cycle Detection), giải quyết phụ thuộc đa nhánh với chính sách gom nút (`AND` / `OR` Join) và tự động mở khóa downstream tasks khi tiền đề hoàn tất.
- 🤖 **AI Diagnostics Worker**: Tích hợp Google Gemini API tự động phân tích nút thắt cổ chai, log sự cố và đề xuất giải pháp kỹ thuật lưu trữ đệm trong JSONB.
- 👥 **Quản lý Không gian Dự án & RBAC**: Phân quyền chi tiết theo vai trò (`OWNER`, `MANAGER`, `COLLABORATOR`, `VIEWER`), chia sẻ báo cáo khách thông qua `GuestLink` có hạn sử dụng.
- 🗄️ **Chuẩn Hóa Database 3NF & Flyway**: 16 bảng chuẩn hóa, tự động tạo cấu trúc và nạp dữ liệu mẫu ban đầu qua Flyway migration.
- 📖 **Interactive Swagger UI**: Kiểm thử API trực quan ngay trên trình duyệt mà không cần cài đặt Postman.

---

## 🛠️ Công Nghệ Sử Dụng (Tech Stack)

| Phân hệ | Công nghệ |
| :--- | :--- |
| **Backend** | Java 17, Spring Boot 3.2.4, Spring Data JPA, Spring Security, Flyway, MapStruct, Lombok, JJWT, SpringDoc OpenAPI 3 |
| **Messaging** | RabbitMQ 3.13 (sự kiện workflow, thông báo), Server-Sent Events (realtime) |
| **AI Service** | Python, FastAPI, Google Gemini (`wpe-ai-service`) |
| **Frontend** | React 18, Vite, TypeScript, Tailwind CSS, Lucide Icons, Zustand |
| **Database** | PostgreSQL 15 Alpine (Dockerized) |
| **DevOps & Tooling** | Docker Desktop, Maven 3.9+, DBeaver, IntelliJ IDEA |

---

## ⚡ Hướng Dẫn Khởi Động Nhanh Trong 1 Phút (Quick Start)

### 1. Bật PostgreSQL và RabbitMQ (Docker)
```bash
cd wpe-backend
docker compose up -d
```
*(PostgreSQL `wpe_db` chạy ở cổng `5432`, RabbitMQ ở cổng `5672`, trang quản lý RabbitMQ ở `15672`)*

### 2. Chạy Backend Spring Boot
Backend phải chạy với profile `dev` (dùng sẵn tài khoản database của `docker-compose.yml` và khóa JWT dành cho máy lập trình). Không bật profile này thì backend dừng ngay vì thiếu biến môi trường `DB_URL`, `JWT_SECRET`...

Mở `wpe-backend` bằng IntelliJ IDEA, đặt **Active profiles: dev** trong *Run/Debug Configurations*, rồi bấm **Run** file `WpeApplication.java`  
*(Hoặc dùng lệnh Terminal)*:
```bash
cd wpe-backend
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run        # Git Bash / macOS / Linux
$env:SPRING_PROFILES_ACTIVE="dev"; ./mvnw spring-boot:run  # PowerShell
```
*Flyway sẽ tự động tạo đủ 16 bảng và nạp sẵn dữ liệu test.*

### 3. Mở Swagger UI để Test API
Truy cập ngay trên trình duyệt:  
👉 **[http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)**

### 4. Chạy Frontend React (Tùy chọn)
```bash
cd wpe-frontend
npm install
npm run dev
```
Truy cập giao diện:  
👉 **[http://localhost:5173](http://localhost:5173)**

---

## 🔑 Tài Khoản Test Sẵn Có (Seed Accounts)

Hệ thống đã nạp sẵn 3 tài khoản trong database để nhóm test ngay:
* **Mật khẩu chung cho tất cả tài khoản**: `Password123!`
* Mật khẩu này chỉ dùng trên máy lập trình (profile `dev`). Bản production (`docker-compose.prod.yml`) tự đổi các tài khoản này sang `SEED_ACCOUNT_PASSWORD` trong `deploy/.env` lúc khởi động, xem `docs/DEPLOY.md` mục 7.

| Username | Email | Quyền Hệ thống | Quyền trong Project mẫu |
| :--- | :--- | :---: | :---: |
| `admin` | admin@pipeline.engine | `ADMIN` | — |
| `alex.kim` | alex.kim@pipeline.engine | `USER` | `OWNER` |
| `sarah.chen` | sarah.chen@pipeline.engine | `USER` | `COLLABORATOR` |

---

## 📚 Bản Đồ Tài Liệu Kỹ Thuật (Documentation Hub)

Toàn bộ tài liệu đặc tả chuẩn (SSOT) và hướng dẫn chi tiết nằm trong thư mục `docs/`:

- 🧭 **[GEMINI.md](GEMINI.md)**: File chỉ đường trung tâm dành cho AI Agent & Kỹ sư khi tiếp cận dự án.
- 👨‍💻 **[Cẩm Nang Cho Thành Viên Nhóm (TEAM_DEVELOPMENT_GUIDE.md)](docs/TEAM_DEVELOPMENT_GUIDE.md)**: Hướng dẫn cài đặt từ A-Z, bảng bắt bệnh FAQ và quy tắc Git.
- 🏛️ **[Kiến Trúc Backend Phân Tầng (backend-architecture.md)](docs/specs/backend-architecture.md)**: Cẩm nang tổ chức code Entity ➔ Repo ➔ Service ➔ DTO ➔ Controller.
- 🔌 **[Cẩm Nang Tích Hợp FE-BE (FRONTEND_BACKEND_INTEGRATION_MAP.md)](docs/FRONTEND_BACKEND_INTEGRATION_MAP.md)**: Danh sách API, DTO và mã lỗi chuẩn.
- 🗄️ **[Cơ Sở Dữ Liệu 3NF & ERD (database-schema.md)](docs/specs/database-schema.md)**: Đặc tả các bảng và ràng buộc toàn vẹn.
- ⚙️ **[Đặc Tả Động Cơ Quy Trình (workflow-engine.md)](docs/specs/workflow-engine.md)**: Máy trạng thái FSM & Thuật toán Kahn DAG.
- 🤖 **[Đặc Tả Trợ Lý AI (ai-diagnostics.md)](docs/specs/ai-diagnostics.md)**: Cấu trúc JSON & cơ chế worker Gemini.
- 🧭 **[Hạn Chế & Hướng Phát Triển (HAN_CHE_VA_HUONG_PHAT_TRIEN.md)](docs/HAN_CHE_VA_HUONG_PHAT_TRIEN.md)**: Các quyết định thiết kế có chủ đích, hạn chế đã biết của backend và thứ tự ưu tiên phát triển tiếp.

---

## ⚖️ Giấy Phép & Đồ Án
Dự án được xây dựng phục vụ môn học **OOAD (Phân tích Thiết kế Hướng đối tượng)** và **J2EE (Lập trình Java Doanh nghiệp)**.
