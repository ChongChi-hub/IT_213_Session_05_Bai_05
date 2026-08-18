# Bài 5: SÁNG TẠO NÂNG CAO — Trợ lý ảo tra cứu CRM & Áp dụng Voucher tự động

**Sinh viên thực hiện:** Đào Trọng Trí (Mã SV: PTIT062)

## 1. Mô Tả Bối Cảnh & Phân Tích Giải Pháp Chịu Lỗi

### Bối cảnh nghiệp vụ
Hệ thống CRM Agent cần thực hiện **chuỗi 2 Tool liên tiếp** (Tool Chaining) trong 1 lượt hội thoại:
1. **Tool 1:** `getCustomerVouchers(customerId)` → Lấy danh sách voucher còn hạn.
2. **Tool 2:** `applyVoucherToInvoice(invoiceId, voucherCode)` → Áp dụng voucher tốt nhất vào hóa đơn.

### Giải pháp chịu lỗi (Fault Tolerance)
Em thiết kế cả 2 Tool theo nguyên tắc **KHÔNG BAO GIỜ ném Exception**:
- Hóa đơn đã thanh toán? → Trả `ApplyVoucherResponse(isSuccess=false, message="Hóa đơn đã thanh toán...")`.
- Voucher hết hạn? → Trả `CustomerVoucherResponse(isSuccess=true, vouchers=[], message="Tất cả đã hết hạn...")`.
- Thiếu tham số? → Trả response với `isSuccess=false` kèm message hướng dẫn.

AI đọc `isSuccess` và `message` để phản hồi tự nhiên cho khách hàng thay vì crash.

## 2. Sơ Đồ Luồng Xử Lý Dữ Liệu (ASCII Flow Diagram)

```
[Khách hàng yêu cầu: "Áp dụng mã giảm giá tốt nhất vào đơn HD999"]
         |
         v
+----------------------------+
|  AI đọc ChatMemory          |
|  Có Customer ID chưa?       |
+----------------------------+
    /              \
   /                \
CHƯA CÓ          ĐÃ CÓ (KH888)
  |                   |
  v                   v
AI hỏi:         +------------------------------+
"Bạn vui lòng   |  TOOL 1: getCustomerVouchers  |
cung cấp mã     |  Input: customerId = "KH888"  |
khách hàng?"     |  Output: [VIP20(20%), WELCOME10(10%)]  |
                 +------------------------------+
                          |
                          v
                 +------------------------------+
                 |  AI PHÂN TÍCH & CHỌN TỐT NHẤT |
                 |  VIP20 (20%) > WELCOME10 (10%)  |
                 |  → Chọn VIP20                   |
                 +------------------------------+
                          |
                          v
                 +--------------------------------------+
                 |  TOOL 2: applyVoucherToInvoice        |
                 |  Input: invoiceId="HD999",             |
                 |         voucherCode="VIP20"            |
                 |  Output: 5,000,000 → 4,000,000 VND    |
                 +--------------------------------------+
                          |
                     /         \
                SUCCESS       FAILED
                  |              |
                  v              v
             AI tổng hợp:   AI thông báo lỗi:
             "Đã áp dụng    "Hóa đơn đã thanh toán,
              VIP20, giá     không thể áp dụng..."
              4,000,000 VND"
```

## 3. Mã Nguồn Java Triển Khai

### 3.1. DTOs (Record Request/Response)

**`VoucherInfo.java`** — Thông tin 1 voucher:
```java
public record VoucherInfo(String voucherCode, int discountPercent, String expiryDate) {}
```

**`CustomerVoucherResponse.java`** — Kết quả Tool 1:
```java
public record CustomerVoucherResponse(boolean isSuccess, List<VoucherInfo> vouchers, String message) {}
```

**`ApplyVoucherResponse.java`** — Kết quả Tool 2:
```java
public record ApplyVoucherResponse(boolean isSuccess, String message, double originalPrice, double discountedPrice) {}
```

### 3.2. `CrmService.java` — 2 phương thức @Tool (xem mã nguồn đầy đủ trong project)

| Tool | Mục đích | Validation phòng thủ |
|---|---|---|
| `getCustomerVouchers` | Tra cứu voucher còn hạn | Check null customerId, check KH tồn tại, lọc voucher hết hạn |
| `applyVoucherToInvoice` | Áp dụng voucher vào hóa đơn | Check null invoiceId/voucherCode, check HD tồn tại, check HD đã thanh toán, check voucher hợp lệ |

### 3.3. `CrmController.java` — Endpoint chat tích hợp ChatMemory động

*(Xem mã nguồn đầy đủ tại `src/main/java/com/rhotels/crm/controller/CrmController.java`)*

## 4. Phân Tích Kỹ Thuật: Luồng Gọi Tool Liên Tiếp (Tool Chaining)

Theo em tìm hiểu, cơ chế Tool Chaining trong Spring AI hoạt động tự động qua vòng lặp nội bộ của `ChatClient`:

### Bước 1: Lượt LLM thứ nhất
- LLM nhận câu hỏi user + danh sách 2 Tool.
- LLM quyết định cần gọi **Tool 1** `getCustomerVouchers("KH888")`.
- Spring AI tự động thực thi `CrmService.getCustomerVouchers("KH888")`.
- **Kết quả Tool 1** (danh sách voucher) được Spring AI tự động **đưa ngược lại vào context** của LLM dưới dạng `ToolResponse` message.

### Bước 2: Lượt LLM thứ hai (tự động, không cần code thêm)
- LLM nhận lại context có thêm kết quả Tool 1.
- LLM phân tích: VIP20 (20%) > WELCOME10 (10%) → chọn VIP20.
- LLM quyết định gọi tiếp **Tool 2** `applyVoucherToInvoice("HD999", "VIP20")`.
- Spring AI thực thi Tool 2 → kết quả lại được đưa ngược vào context.

### Bước 3: Lượt LLM thứ ba (tổng hợp)
- LLM nhận context có đầy đủ kết quả cả 2 Tool.
- LLM không cần gọi thêm Tool nào → sinh câu trả lời tự nhiên cho khách hàng.

**Điểm mấu chốt:** Developer **KHÔNG cần viết code điều phối** (orchestration) giữa 2 Tool. Spring AI Engine tự động:
1. Phát hiện LLM muốn gọi Tool (qua `tool_calls` trong response).
2. Thực thi Tool Java tương ứng.
3. Đưa kết quả ngược lại cho LLM.
4. Lặp lại cho đến khi LLM trả text thuần (không có `tool_calls`).

Toàn bộ chuỗi Tool Chaining diễn ra trong **1 lần gọi `chatClient.prompt().call()`** duy nhất.
