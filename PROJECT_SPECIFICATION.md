# CHILD SAFETY TRACKER - SPECIFICATION DOCUMENT (PROJECT_SPECIFICATION.md)

> **Dự án**: CHILD SAFETY TRACKER  
> **Phiên bản tài liệu**: 2.0.0  
> **Ngày phê duyệt**: 10/11/2026  
> **Tác giả**: Senior Software Architect & Technical Product Analyst  
> **Trạng thái**: Đã phê duyệt kiến trúc - Chuẩn bị thực thi  

---

## 1. TỔNG QUAN VÀ MỤC TIÊU SẢN PHẨM

### 1.1. Bối cảnh thị trường & Vấn đề thực tế
Trong môi trường đô thị hiện đại tại Việt Nam, sự an toàn của trẻ em trên lộ trình di chuyển hàng ngày (từ nhà tới trường học, điểm học thêm và quay về nhà) là mối quan tâm hàng đầu của các bậc phụ huynh. Các nguy cơ tiềm ẩn bao gồm:
1. Trẻ đi lạc hoặc tự ý chuyển hướng đến các khu vực không an toàn (quán net, khu vực sông hồ, công trình nguy hiểm).
2. Trẻ gặp sự cố trên đường (tai nạn giao thông, người lạ tiếp cận, trễ xe buýt đưa đón).
3. Các thiết bị định vị thương mại trên thị trường thường có 2 nhược điểm lớn:
   - **Báo động giả tràn lan (Alert Fatigue)**: Cứ một bước nhảy GPS trong nhà (GPS drift) hoặc mất sóng là gửi còi báo động khiến phụ huynh hoảng loạn và dần vô hiệu hóa thông báo.
   - **Theo dõi xâm phạm quyền riêng tư cực đoan**: Cố gắng giám sát từng giây từng phút thay vì phát hiện điểm bất thường dựa trên quy luật sinh hoạt tự nhiên.

### 1.2. Tuyên ngôn mục tiêu sản phẩm (Product Mission)
**CHILD SAFETY TRACKER** là giải pháp IoT & AI giám sát an toàn hành trình cho trẻ em theo triết lý: **"Bảo vệ thông minh, không làm phiền, phát hiện đúng lúc"**.
- Hệ thống hỗ trợ mô hình **1 Phụ huynh – 1 Trẻ em – 1 Thiết bị đeo riêng biệt**.
- Thiết bị đeo (ESP32 + NEO-M8N GPS + SIMCom A7680C 4G) tự động thu thập vị trí, tốc độ, trạng thái chuyển động và tín hiệu khẩn cấp SOS.
- Phụ huynh theo dõi trạng thái con qua ứng dụng di động Android (Kotlin Jetpack Compose).
- Lõi AI (Isolation Forest + Rule-based Heuristics) đóng vai trò một "người bảo mẫu ảo" học thói quen di chuyển chuẩn của trẻ, kịp thời phát hiện và giải thích các hành trình dị biệt (lệch tuyến, xuất phát sai giờ, tốc độ phi thường, dừng đỗ bất thường) mà không gây báo động rác.

---

## 2. CHÂN DUNG NGƯỜI DÙNG & ĐỐI TƯỢNG SỬ DỤNG

### 2.1. Phụ huynh (Parent / Primary Actor)
- **Độ tuổi**: 30 - 45 tuổi.
- **Đặc điểm**: Bận rộn công việc văn phòng hoặc kinh doanh; không thể liên tục mở màn hình điện thoại 24/7 để nhìn chấm xanh GPS di chuyển.
- **Nhu cầu cốt lõi**:
  - Nhận biết ngay lập tức con đã đến trường an toàn vào buổi sáng chưa và đã về đến nhà lúc chiều chưa.
  - Được cảnh báo khẩn cấp trong vòng < 5 giây nếu trẻ bấm nút cứu hộ SOS hoặc ra khỏi ranh giới an toàn trong giờ học.
  - Xem báo cáo tổng hợp hành trình cuối ngày với các đánh giá trực quan (Bình thường / Cần chú ý / Thiếu dữ liệu).
- **Môi trường sử dụng**: Smartphone Android 10.0+ (Samsung, Xiaomi, Oppo, Google Pixel).

### 2.2. Trẻ em (Child / Wearer / Beneficiary)
- **Độ tuổi**: 6 - 14 tuổi (Học sinh tiểu học và trung học cơ sở).
- **Đặc điểm**: Vận động nhiều, hay quên sạc pin thiết bị, dễ bấm nhầm nút hoặc làm rơi rớt thiết bị.
- **Tương tác với thiết bị**:
  - Không cần thao tác phức tạp: Thiết bị tự động chạy khi bật nguồn.
  - Màn hình nhỏ (TFT ST7789) hiển thị đồng hồ giờ học, trạng thái pin, trạng thái sóng GPS/4G.
  - Phím bấm vật lý khẩn cấp SOS (nhấn giữ 3 giây) khi gặp tình huống nguy hiểm để gửi tọa độ tức thời về máy ba mẹ.

---

## 3. PHẠM VI SẢN PHẨM & CÁC CA SỬ DỤNG CHÍNH (USE CASES)

```mermaid
usecaseDiagram
    actor "Phụ Huynh" as Parent
    actor "Trẻ Em" as Child
    actor "Hệ Thống IoT" as IoTDevice
    actor "AI Engine" as AI

    package "CHILD SAFETY TRACKER SYSTEM" {
        usecase "UC01: Đăng nhập & Ghép đôi Thiết bị con" as UC01
        usecase "UC02: Xem vị trí thời gian thực & Pin" as UC02
        usecase "UC03: Thiết lập Vùng An Toàn & Lịch Học" as UC03
        usecase "UC04: Nhận cảnh báo tức thời (SOS, Ra Vùng)" as UC04
        usecase "UC05: Xem Đánh giá Hành trình AI" as UC05
        usecase "UC06: Gửi tọa độ & Trạng thái 4G" as UC06
        usecase "UC07: Bấm SOS Khẩn Cấp" as UC07
        usecase "UC08: Phân tích Dị biệt & Tạo Baseline" as UC08
    }

    Parent --> UC01
    Parent --> UC02
    Parent --> UC03
    Parent --> UC04
    Parent --> UC05

    Child --> UC07
    IoTDevice --> UC06
    IoTDevice --> UC07
    AI --> UC08
    UC08 ..> UC05 : Phục vụ
```

### Chi tiết các Ca sử dụng chính:
- **UC01: Ghép đôi Thiết bị (Pairing & Profile)**: Phụ huynh đăng ký tài khoản, nhập mã IMEI/DeviceID của thiết bị ESP32, nhập tên trẻ, trường học và tạo hồ sơ giám sát.
- **UC02: Theo dõi Thời gian thực (Live Tracking)**: Phụ huynh xem vị trí hiện tại trên bản đồ OpenStreetMap/MapLibre, xem số vệ tinh (GPS Satellites), tốc độ hiện tại, thời điểm cập nhật cuối và mức pin thiết bị.
- **UC03: Vùng An toàn theo Lịch trình (Scheduled Geofencing)**: Thiết lập vùng "Trường Tiểu học" (bán kính 200m) gắn với lịch học từ 07:30 - 16:30 thứ 2 đến thứ 6. Nếu trẻ rời trường trong khung giờ này, kích hoạt cảnh báo vi phạm lịch trình.
- **UC04: Tiếp nhận Cảnh báo Đa cấp độ**: Phân tách rõ ràng:
  - Cảnh báo Khẩn cấp (High Priority): Bấm SOS, Ra khỏi trường giờ học, Mất kết nối bất thường kéo dài (> 30 phút). Kích hoạt còi âm thanh to trên Android.
  - Thông báo Hoạt động (Info): Con đã đến trường lúc 07:15; Con đã về đến nhà lúc 17:10.
- **UC05: Báo cáo Hành trình & Giải thích AI (Explainable AI Evaluation)**: Xem lại chuyến đi của con với 3 phân loại (`NORMAL`, `ANOMALOUS`, `INSUFFICIENT_DATA`), chỉ số bất thường `anomaly_score` kèm giải thích tường minh (VD: "Chuyến đi phát hiện thời gian dừng 25 phút tại điểm lạ", "Tốc độ di chuyển 42 km/h vượt quá tốc độ đi bộ học sinh").
- **UC07: Phát tín hiệu SOS khẩn cấp**: Trẻ nhấn giữ phím SOS trong 3 giây. ESP32 lập tức phát chuông rung phản hồi cho trẻ biết tín hiệu đã được gửi, đồng thời ép modem 4G gửi gói tin SOS ưu tiên cao nhất lên Backend và đẩy Firebase Cloud Messaging (FCM) tới máy phụ huynh.

---

## 4. BẢNG SO SÁNH HIỆN TRẠNG (AS-IS) VÀ ĐỀ XUẤT NÂNG CẤP (TO-BE)

| Thành phần | Hiện trạng trong Codebase (AS-IS) | Đề xuất Nâng cấp cho Child Safety Tracker (TO-BE) |
| :--- | :--- | :--- |
| **Thực thể Dữ liệu** | `User.js` (chỉ có username, password); `Device.js` (userId, deviceId, name). Không có khái niệm Trẻ em hay Hồ sơ sinh hoạt. | Tách bạch `User` (Phụ huynh), `Child` (Hồ sơ trẻ, ngày sinh, trường học), `Device` (IMEI, pin, firmware version, trạng thái ghép nối). |
| **Phần cứng IoT** | ESP32 đọc NEO-M8N, xuất ra TFT ST7789, gửi HTTP GET lên ThingSpeak mỗi 20s. **Chưa có nút bấm SOS, chưa đo điện áp pin (ADC), chưa có bộ đệm offline**. | Thêm ngắt GPIO nút SOS cứng, bộ phân áp ADC đo % pin Li-ion, lưu SPIFFS/NVS khi mất sóng 4G; hỗ trợ gửi trực tiếp về Backend Node.js qua HTTP/MQTT song song ThingSpeak. |
| **Hạ tầng GPS Cloud** | Hoàn toàn phụ thuộc vào ThingSpeak Channel 3348114 (15s rate limit, công khai, trễ cao). Android fetch trực tiếp ThingSpeak. | Kiến trúc Dual-Run: ESP32 gửi trực tiếp về Backend Node.js (`POST /api/gps/ingest`) với độ trễ < 2s; duy trì ThingSpeak làm kênh dự phòng phụ (Secondary Fallback). |
| **Vùng an toàn (Geofence)** | `Geofence.js` chỉ có tâm (lat, lng) và bán kính (radius). Không có yếu tố thời gian hay lịch học. | Nâng cấp thành **Scheduled Safe Zones**: Liên kết vùng an toàn với Lịch biểu tuần (Time Windows, Days of Week, Active Hours). |
| **Cảnh báo (Alerts)** | Lưu DB và xử lý Rule engine cục bộ trên Android. Chưa có Push Notification từ Server khi tắt app. | Xây dựng Server-side Alert Daemon + Firebase Cloud Messaging (FCM) gửi thông báo đẩy tức thời ngay cả khi phụ huynh tắt ứng dụng. |
| **Mô hình AI** | FastAPI + Isolation Forest trên 7 đặc trưng chuyến đi (`model.py`), giải thích heuristic, phân loại 3 trạng thái. | Giữ nguyên kiến trúc Isolation Forest hiện tại, bổ sung: Trọng số khung giờ học (Time-of-day penalty), so sánh độ lệch khoảng cách với Route Baseline GPX, ngưỡng phát hiện đi xe máy/ô tô bất ngờ. |
| **Ứng dụng Android** | Kotlin Jetpack Compose, OpenStreetMap, Keystore AES-256 GCM mã hóa mật khẩu, 4 tab (Dashboard, Map, History/AI, Alerts). | Giữ giao diện Compose hiện đại, bổ sung Widget trạng thái an toàn của con ở Home, màn hình chi tiết SOS khẩn cấp, màn hình quản lý thời khóa biểu con. |

---

## 5. YÊU CẦU CHỨC NĂNG CHI TIẾT (FUNCTIONAL REQUIREMENTS)

### 5.1. Thiết bị Phần cứng ESP32 (Hardware Layer)
- **FR-HW-01 (Định vị)**: Khởi tạo module NEO-M8N ở UART1 (baud 9600), phân giải chuẩn NMEA thông qua `TinyGPS++`. Lọc bỏ các mẫu có số vệ tinh $< 4$ hoặc giá trị HDOP $> 2.5$.
- **FR-HW-02 (Truyền thông 4G)**: Điều khiển module SIMCom A7680C qua UART2 (baud 115200). Đăng ký mạng 4G LTE tự động (APN Vinaphone/Viettel/Mobifone).
- **FR-HW-03 (Nút SOS Khẩn cấp)**: Sử dụng nút nhấn cơ học gắn GPIO (VD: GPIO 15/34) kích hoạt ngắt phần cứng (Interrupt). Nhấn giữ $> 3$ giây kích hoạt cờ ưu tiên gửi sự kiện SOS kèm tọa độ hiện thời ngay lập tức, bỏ qua chu kỳ chờ 20 giây thông thường.
- **FR-HW-04 (Giám sát Năng lượng Pin)**: Đọc điện áp pin Li-po 3.7V thông qua chân ADC (cầu phân áp $100k\Omega / 100k\Omega$). Tính toán phần trăm pin ($3.3V = 0\%$, $4.2V = 100\%$) và đóng gói vào payload truyền về máy chủ.
- **FR-HW-05 (Bộ đệm ngoại tuyến Offline Buffer)**: Khi xe đi vào vùng hầm hoặc mất sóng 4G (`AT+CGATT?` trả về 0), ghi nhận các điểm GPS vào Flash SPIFFS (tối đa 500 điểm). Khi có sóng 4G trở lại, tự động truyền tải tuần tự (Burst upload) lên máy chủ.
- **FR-HW-06 (Hiển thị TFT trực quan)**: Màn hình TFT ST7789 hiển thị: Trạng thái GPS (Vệ tinh, Fix 3D), Tốc độ di chuyển, % Pin, Tình trạng kết nối 4G và Chế độ SOS khi kích hoạt.

### 5.2. Hệ thống Máy chủ Backend (Node.js & Express)
- **FR-BE-01 (Nhận nạp dữ liệu Ingestion)**: Cung cấp endpoint bảo mật `POST /api/gps/ingest` tiếp nhận payload từ ESP32 xác thực bằng Secret Device Token. Tần suất chấp nhận tối đa 5 giây/lần.
- **FR-BE-02 (Bộ lọc & Làm sạch Real-time)**: Áp dụng thuật toán Haversine loại bỏ GPS jump ($v_{implied} > 120$ km/h), triệt tiêu GPS drift khi đứng yên ($r \le 25m, v \le 1.5$ km/h).
- **FR-BE-03 (Engine Kiểm tra Luật Server-side)**:
  - Kiểm tra xem tọa độ mới có nằm trong Safe Zone hợp lệ hay không.
  - So sánh với bảng lịch trình `Schedule` xem con có đang ở đúng vị trí theo thời khóa biểu không.
  - Kích hoạt cảnh báo tức thời `Alert` và lưu vào MongoDB nếu phát hiện vi phạm.
- **FR-BE-04 (Quản lý Quan hệ Phụ huynh - Con cái)**: Quản lý ràng buộc 1-1 hoặc 1-N giữa tài khoản phụ huynh, hồ sơ con cái và mã phần cứng thiết bị.
- **FR-BE-05 (Cổng giao tiếp AI Proxy)**: Điều phối dữ liệu feeds/trips tới Python AI Service, nhận kết quả đánh giá và lưu trữ bền vững vào `ai_assessments`.

### 5.3. Dịch vụ Trí tuệ Nhân tạo (Python FastAPI AI Engine)
- **FR-AI-01 (Phân đoạn Hành trình Trip Segmentation)**: Tách các chuỗi tọa độ liên tục thành từng chuyến đi dựa trên khoảng ngắt thời gian ($> 5$ phút) hoặc khoảng cách dừng đỗ ($> 100$ mét).
- **FR-AI-02 (Trích xuất 8 Đặc trưng Hành trình)**: Quãng đường (km), Thời lượng (phút), Tốc độ TB, Tốc độ Max, Độ lệch chuẩn tốc độ, Tỷ lệ thời gian dừng, Gia tốc lớn nhất, và Điểm lệch thời gian xuất phát so với thói quen.
- **FR-AI-03 (Mô hình Dị biệt Isolation Forest)**: Sử dụng thuật toán Isolation Forest kết hợp RobustScaler đã được huấn luyện với tập dữ liệu di chuyển mẫu để tính `anomaly_score` $\in [0.0, 1.0]$.
- **FR-AI-04 (Bộ phân loại 3 trạng thái & Giải thích)**:
  - Phân định rạch ròi: `NORMAL`, `ANOMALOUS`, `INSUFFICIENT_DATA`.
  - Sinh mảng chuỗi `reasons` bằng tiếng Việt tường minh (Ví dụ: "Hành trình có thời gian dừng bất thường 22 phút", "Lộ trình lệch đáng kể so với hành lang Nhà - Trường").
- **FR-AI-05 (Lập hồ sơ Thói quen Baseline Profile)**: Tự động tổng hợp dữ liệu 20 chuyến đi gần nhất tạo ngưỡng giới hạn (Bounding box không gian, dải thời gian xuất phát, dải thời lượng) để làm mốc đối chứng.

### 5.4. Ứng dụng Di động Phụ huynh (Android Kotlin Compose)
- **FR-AND-01 (Bản đồ Trực quan Trẻ em)**: Hiển thị avatar của con trên nền bản đồ OpenStreetMap/MapLibre. Vòng tròn bán kính độ chính xác GPS, vệt đường di chuyển trong ngày (Polyline có mã màu theo trạng thái: Xanh lá = Di chuyển bình thường, Đỏ = Điểm dị biệt).
- **FR-AND-02 (Thẻ Trạng thái Nhanh - Child Status Card)**: Nằm ngay đầu màn hình chính, thông báo trạng thái hiện thời của con: "Đang ở Trường học (từ 07:20)", "Đang di chuyển trên đường về", "Thiết bị ngoại tuyến 15 phút trước".
- **FR-AND-03 (Khu vực Đánh giá Hành trình AI)**: Hiển thị danh sách các chuyến đi trong ngày kèm badge màu:
  - Xanh lá: Bình thường (Normal).
  - Vàng/Đỏ: Bất thường (Anomalous) kèm nút bấm "Xem phân tích chi tiết" mở BottomSheet giải thích cặn kẽ các thông số vật lý và lý do AI phát hiện.
  - Xám: Chưa đủ dữ liệu (Insufficient Data) cho các cuốc di chuyển quá ngắn (< 3 phút hoặc < 50m).
- **FR-AND-04 (Màn hình Phản ứng Khẩn cấp SOS)**: Khi có tín hiệu SOS, ứng dụng phát âm thanh cảnh báo ưu tiên cao, bật pop-up khẩn cấp hiển thị vị trí chính xác của con, nút gọi điện thoại trực tiếp cho người thân hoặc cơ quan chức năng, và chỉ dẫn đường nhanh nhất qua Google Maps.
- **FR-AND-05 (Bảo mật Phiên & Ghi nhớ)**: Cơ chế đăng nhập an toàn với Keystore AES-256 GCM, hỗ trợ "Ghi nhớ tài khoản", tự động đăng xuất khi đóng phiên nếu người dùng không chọn lưu.

---

## 6. YÊU CẦU PHI CHỨC NĂNG (NON-FUNCTIONAL REQUIREMENTS)

### 6.1. Hiệu năng & Độ trễ (Performance & Latency)
- **Độ trễ cập nhật vị trí**: Tối đa 3 giây từ khi ESP32 truyền gói tin 4G đến khi vị trí hiển thị trên màn hình Android của phụ huynh (khi sử dụng kết nối trực tiếp Backend).
- **Thời gian phản hồi SOS**: Tối đa $\le 2.0$ giây từ khi bấm nút cơ học đến khi chuông điện thoại phụ huynh rung lên.
- **Thời gian suy luận AI**: API `/analyze/trip` trên FastAPI xử lý một chuyến đi gồm 500 điểm GPS trong vòng $< 300$ ms.

### 6.2. Năng lượng & Tuổi thọ Pin Thiết bị Đeo (Power Efficiency)
- Thiết bị sử dụng pin Li-po dung lượng $1000 - 1200\text{ mAh}$.
- **Chế độ hoạt động thông minh**:
  - Khi phát hiện trẻ đang ngồi yên trong lớp (gia tốc đứng yên $> 5$ phút), giảm tần suất gửi GPS từ 20s/lần xuống 120s/lần để tiết kiệm pin.
  - Khi phát hiện đang di chuyển, tự động nâng tần suất lên 15 - 20s/lần.
  - Đảm bảo thời lượng hoạt động liên tục tối thiểu **14 - 16 tiếng** (đáp ứng trọn vẹn 1 ngày học tập và di chuyển của trẻ từ 06:00 đến 21:00).

### 6.3. Chi phí Dữ liệu Di động (Cellular Data Optimization)
- Dung lượng payload JSON mỗi lần gửi tối ưu $\le 180\text{ bytes}$.
- Với chu kỳ gửi 20s một lần trong 12 tiếng hoạt động/ngày, tổng dung lượng tiêu thụ ước tính $\approx 11.6\text{ MB/tháng}$, hoàn toàn tương thích với các gói cước IoT 4G siêu rẻ (khoảng 10.000 - 20.000 VNĐ/tháng).

### 6.4. Bảo mật & Toàn vẹn Dữ liệu (Security & Privacy)
- Toàn bộ giao tiếp giữa Android, Backend và AI Service phải mã hóa qua HTTPS/TLS 1.3.
- Mật khẩu người dùng được băm bằng `bcrypt` (độ dài muối salt round = 10). Mật khẩu trên điện thoại chỉ được lưu trong `EncryptedSharedPreferences` backed bởi Android Hardware Keystore (AES-256-GCM).
- Thiết bị ESP32 xác thực thông qua cặp khóa `Device Token` duy nhất trong header, ngăn chặn giả mạo vị trí.

---

## 7. RỦI RO KỸ THUẬT VÀ PHƯƠNG ÁN GIẢM THIỂU (RISK MANAGEMENT)

| Mã rủi ro | Mô tả Rủi ro Kỹ thuật | Mức độ | Phương án Giảm thiểu Cụ thể |
| :---: | :--- | :---: | :--- |
| **RSK-01** | **GPS Drift trong phòng học**: Khi trẻ ở trong lớp, sóng GPS phản xạ tường gây hiện tượng nhảy vị trí giả ngoài đường. | CAO | Tích hợp thuật toán Stationary Window Filtering trong `GpsCleaningPipeline`: Nếu $90\%$ các điểm trong cửa sổ 5 phút nằm trong bán kính 25m, gom cụm thành trạng thái `STOPPED`, không tính thêm quãng đường, không kích hoạt cảnh báo ra khỏi trường. |
| **RSK-02** | **Nghẽn mạng 4G / Hết tiền SIM**: SIMCom A7680C không kết nối được mạng Internet. | TRUNG BÌNH | Thiết bị lưu dữ liệu vào bộ đệm SPIFFS cục bộ; khi kết nối mạng được tái lập, đẩy bù dữ liệu lên server với timestamp gốc. Hiển thị cảnh báo "Mất tín hiệu kết nối thiết bị" trên Android sau 10 phút. |
| **RSK-03** | **Báo động giả AI (False Alarm)**: Mô hình Isolation Forest coi chuyến đi ngày mưa (đi chậm hơn) là bất thường nguy hiểm. | CAO | **Kiến trúc Cảnh báo 2 Tầng**: Điểm dị biệt AI (`anomaly_score > 0.65`) chỉ gán nhãn `ANOMALOUS` trong mục Báo cáo để phụ huynh xem lại lúc rảnh rỗi. TUYỆT ĐỐI KHÔNG hú còi khẩn cấp nếu không vi phạm các luật an toàn cứng (SOS, ngoài vùng an toàn). |
| **RSK-04** | **Trẻ em bấm nhầm nút SOS**: Nút bấm bị cạ vào balo kích hoạt chuông báo động giả. | TRUNG BÌNH | Thiết kế mạch phần cứng: Yêu cầu nhấn giữ liên tục trong **3.0 giây** kèm chuông buzzer bíp 3 tiếng phản hồi để trẻ biết nhả tay nếu vô tình cạ nút. |
| **RSK-05** | **Cold Start AI**: Khi hệ thống mới chạy chưa có đủ dữ liệu lịch sử để huấn luyện mô hình. | TRUNG BÌNH | Cơ chế Fallback sang Heuristic Baseline chuẩn (đã được xây dựng sẵn từ 2 file GPX đi bộ Nhà - Trường mẫu) kết hợp kiểm tra luật biên (Boundary rules) cho đến khi tích lũy đủ $\ge 15$ chuyến đi thật. |

---

## 8. TIÊU CHÍ NGHIỆM THU TỔNG THỂ (ACCEPTANCE CRITERIA)
1. **Thiết bị IoT**: Chạy ổn định liên tục 12 tiếng không treo chip; tự khôi phục kết nối 4G khi bị mất sóng; nhấn giữ nút SOS 3 giây phát hiện thành công 10/10 lần thử nghiệm.
2. **Backend**: Tiếp nhận dữ liệu GPS liên tục với tải 10 thiết bị không trễ; lưu trữ và phân loại đầy đủ các bảng dữ liệu MongoDB; tính năng xác thực JWT hoạt động chuẩn xác.
3. **AI Engine**: Đạt độ chính xác nhận diện bất thường $\ge 90\%$ trên tập kiểm thử (16/16 test case hiện hành trong `test_ai_service.py` pass); không bị nhầm lẫn giữa việc đứng yên trong lớp học và đi lạc.
4. **Ứng dụng Android**: Bản đồ tải mượt mà trên các máy thử nghiệm; cảnh báo vi phạm vùng an toàn xuất hiện trong vòng $\le 5$ giây; đăng nhập ghi nhớ tài khoản an toàn với Keystore; hiển thị đầy đủ giải thích hành trình AI.