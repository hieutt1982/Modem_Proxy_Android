COMPATIBILITY PROXY 1.3.0

MỤC ĐÍCH
- Trình duyệt Android kết nối HTTP tới Proxy cục bộ.
- Proxy kết nối tới modem bằng HTTP hoặc HTTPS và TLS do người dùng chọn.
- Proxy chuyển tiếp các đường dẫn modem, bao gồm đường dẫn gốc như /cgi-bin/..., ảnh, CSS, JavaScript, POST, cookie và chuyển hướng.
- Không cần biết hãng hoặc model modem.

CÁCH CHẠY
1. Giải nén thư mục.
2. Cài Node.js phiên bản 18 trở lên.
3. Mở terminal trong thư mục và chạy: npm start
4. Trên chính thiết bị đang chạy Node.js, mở: http://127.0.0.1:3000/
5. Nhập IP, giao thức, cổng và TLS.
6. Bấm LƯU VÀ MỞ MODEM.

LƯU Ý
- Trang cấu hình là trang đầu tiên tại /.
- Sau khi lưu, nút kết nối mở giao diện gốc modem tại /_modem/. Các đường dẫn gốc modem được chuyển tiếp trực tiếp, ví dụ:
  http://127.0.0.1:3000/cgi-bin/login.asp
- Các đường dẫn /device/... cũ vẫn được hỗ trợ.
- Proxy chỉ bind vào 127.0.0.1, không mở ra mạng LAN/Internet.
- Tắt xác minh chứng chỉ chỉ nên dùng với modem tin cậy trong mạng nội bộ.
- Node.js/OpenSSL có thể đã loại bỏ một số TLS/cipher cũ; không thể đảm bảo mọi modem cũ đều kết nối được.
- Đây là reverse proxy HTTP/HTTPS. Các giao thức riêng ngoài HTTP/HTTPS hoặc WebSocket đặc thù có thể cần bổ sung.
\nTÙY CHỌN IPv4/IPv6 (1.4.0)\n- Tự động: Node.js tự chọn theo địa chỉ/ DNS.\n- Chỉ IPv4: ép kết nối bằng IPv4.\n- Chỉ IPv6: ép kết nối bằng IPv6.\n- Nếu nhập địa chỉ IP dạng literal, nên chọn đúng phiên bản tương ứng hoặc để Tự động.\n