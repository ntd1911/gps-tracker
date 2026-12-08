# Cảnh báo SMS trong chuyến đi

Hệ thống đang dùng kênh ThingSpeak 3348114. AI Service cung cấp các tuyến mẫu qua `GET /live/routes` với header `X-API-Key`. Backend đối chiếu các điểm mới theo từng chiều nhà ↔ trường và lưu cảnh báo trong MongoDB. Màn hình Cảnh báo trên Android cho phép mở bản đồ và xác nhận Đã xem.

## Nối thiết bị thật

1. Trong `backend/.env`, đặt `LIVE_PARENT_ID` bằng ID tài khoản phụ huynh trong MongoDB và `LIVE_DEVICE_TOKEN` bằng một khóa ngẫu nhiên riêng cho thiết bị. Có thể tạo khóa với `node -e "console.log(require('crypto').randomBytes(32).toString('hex'))"`. Số nhận SMS là số mới nhất của tài khoản trong collection phones. Đăng ký số qua `POST /api/phone` với JWT của chính phụ huynh và JSON `{"phoneNumber":"+84..."}`.
2. Cung cấp URL HTTPS của backend mà thiết bị 4G truy cập được. Cài chứng chỉ CA tương ứng vào kho chứng chỉ của A7680C. Tạo `hardware/include/live_config.h` theo mẫu bên dưới. Đặt URL gốc, bỏ dấu gạch chéo cuối URL.
3. Chạy AI và backend theo lệnh của dự án. Tại thư mục hardware, dùng `pio run -t upload` để nạp ESP32. Cài bản Android mới và đăng nhập bằng tài khoản đã cấu hình.
4. Khi kiểm tra ngoài thực địa, mở màn hình Cảnh báo để xem thời điểm, tọa độ, lý do. Sau SMS đầu, bấm Đã xem để hủy lần nhắc. Nếu vẫn có GPS ngoài mức thường lệ và chưa xác nhận, lệnh thứ hai được tạo sau ít nhất ba phút kể từ khi backend nhận xác nhận gửi thành công từ module.

```cpp
#pragma once
#define LIVE_BACKEND_URL "https://your-backend.example"
#define LIVE_DEVICE_TOKEN "same-random-device-key-as-backend"
#define LIVE_CA_CERT "your-root-ca.pem"
```

## Kiểm tra trước khi nạp thiết bị

Tại thư mục backend, chạy `node --test live/evaluate.test.js`. Bộ thử phát lại chuyến thường, lệch tuyến, điểm trùng, về đúng đích, dừng lâu, đi nhanh và đi chậm. Để kiểm tra số chuyến model đã học, gọi `GET /health` của AI Service.

Mốc thử hiện tại là 15 m và hai điểm liên tiếp đối với lệch tuyến. Để xác lập tuyến cần ít nhất hai ngày có chuyến bình thường cùng đường. Các quy tắc hành vi cần dữ liệu của ít nhất ba chuyến gần đoạn đang đi. Dữ liệu cách nhau quá 90 giây sẽ ngắt theo dõi cho đến khi xác định lại điểm xuất phát. Nếu ESP32 mất điện ngay khi modem đang gửi và chưa biết kết quả, firmware bỏ qua việc gửi lại chính lệnh đó để tránh hai SMS giống nhau.
