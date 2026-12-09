# Compatibility Proxy Android 1.0.0

Ứng dụng Android chuyển chức năng reverse proxy HTTP/HTTPS của `Compatibility_Proxy_IPv4_IPv6_v1_4` sang APK.

## Build APK bằng GitHub
1. Tạo repository GitHub mới.
2. Giải nén và upload toàn bộ thư mục dự án này lên repository (các thư mục `.github` phải được giữ lại).
3. Mở tab **Actions** → **Build Android APK** → **Run workflow**.
4. Khi chạy xong, mở workflow vừa chạy, kéo xuống **Artifacts** và tải `CompatibilityProxy-debug-apk`.
5. Giải nén artifact và cài `app-debug.apk` trên Android.

Workflow cũng tự chạy khi push code lên nhánh `main` hoặc `master`.

## Sử dụng
1. Mở ứng dụng, bấm **KHỞI ĐỘNG PROXY**.
2. Cấu hình giao thức HTTP/HTTPS, IP modem, IPv4/IPv6/tự động, cổng, TLS và kiểm tra chứng chỉ.
3. Bấm **LƯU VÀ MỞ MODEM**.
4. Proxy lắng nghe riêng trên `127.0.0.1:3000`; truy cập trên chính điện thoại tại `http://127.0.0.1:3000/`.

## Khác biệt kỹ thuật cần biết
- Android không dùng OpenSSL của Node.js. TLS protocol/cipher bị giới hạn bởi Android OS, nhà cung cấp TLS và thiết bị. Nếu Android đã loại bỏ TLS 1.0/1.1 hoặc cipher cũ, ứng dụng không thể tự khôi phục chỉ bằng cấu hình.
- Chọn `custom` hiện chỉ lọc các cipher suite Android có sẵn nếu tên suite được liệt kê trong chuỗi nhập hoặc chuỗi có `ALL`; đây **không phải** bộ phân tích cú pháp OpenSSL hoàn chỉnh (`@SECLEVEL=0` không có ý nghĩa tương đương trên Android).
- IPv4/IPv6 được ép bằng bộ phân giải DNS và lọc địa chỉ theo họ IP. Khi nhập IP literal, hãy chọn đúng IPv4/IPv6 hoặc để tự động.
- Tắt kiểm tra chứng chỉ sẽ chấp nhận chứng chỉ không tin cậy và bỏ qua kiểm tra hostname. Chỉ sử dụng với modem đáng tin cậy trong mạng nội bộ.
- Ứng dụng chỉ bind `127.0.0.1`, không mở cổng proxy ra Wi-Fi/LAN/Internet.
- Proxy chuyển tiếp HTTP/HTTPS, các phương thức và đường dẫn modem, cookie, header, POST và redirect cùng origin. WebSocket/CONNECT hoặc giao thức không phải HTTP không nằm trong phạm vi bản này.

## Thành phần
- `MainActivity.java`: giao diện WebView và điều khiển dịch vụ.
- `ProxyService.java`: foreground service giữ proxy chạy nền.
- `ProxyServer.java`: HTTP server cục bộ và chuyển tiếp tới modem.
- `ProxyConfig.java`: cấu hình được lưu trong SharedPreferences.
- `app/src/main/assets/settings.html`: giao diện cấu hình gốc.
- `.github/workflows/build.yml`: GitHub Actions build APK.
