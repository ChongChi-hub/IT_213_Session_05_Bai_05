package com.rhotels.crm.service;

import com.rhotels.crm.dto.ApplyVoucherResponse;
import com.rhotels.crm.dto.CustomerVoucherResponse;
import com.rhotels.crm.dto.VoucherInfo;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class CrmService {

    // ===== Dữ liệu giả lập (thay bằng DB trong thực tế) =====
    private static final Map<String, List<VoucherInfo>> CUSTOMER_VOUCHERS = Map.of(
            "KH888", List.of(
                    new VoucherInfo("VIP20", 20, "2026-12-31"),
                    new VoucherInfo("WELCOME10", 10, "2026-09-30")
            ),
            "KH999", List.of(
                    new VoucherInfo("NEWYEAR15", 15, "2026-01-31")  // Đã hết hạn
            )
    );

    private static final Map<String, Double> INVOICE_PRICES = Map.of(
            "HD999", 5000000.0,
            "HD888", 3000000.0
    );

    // Theo dõi hóa đơn đã thanh toán
    private static final Map<String, Boolean> INVOICE_PAID = Map.of(
            "HD999", false,
            "HD888", true  // Đã thanh toán → không thể áp voucher
    );

    // ===== TOOL 1: Tra cứu danh sách voucher của khách hàng =====
    @Tool(description = "Tra cứu danh sách mã giảm giá (voucher) còn hiệu lực của khách hàng "
            + "dựa trên mã khách hàng (customerId, ví dụ: KH888). "
            + "Trả về danh sách voucher gồm mã, phần trăm giảm giá và ngày hết hạn.")
    public CustomerVoucherResponse getCustomerVouchers(String customerId) {
        // Validation phòng thủ: kiểm tra null
        if (customerId == null || customerId.isBlank()) {
            return new CustomerVoucherResponse(false, List.of(),
                    "Lỗi: Thiếu mã khách hàng. Vui lòng hỏi khách hàng cung cấp số điện thoại hoặc mã KH.");
        }

        // Kiểm tra khách hàng tồn tại
        List<VoucherInfo> vouchers = CUSTOMER_VOUCHERS.get(customerId.toUpperCase());
        if (vouchers == null || vouchers.isEmpty()) {
            return new CustomerVoucherResponse(false, List.of(),
                    "Không tìm thấy voucher nào cho khách hàng " + customerId + ".");
        }

        // Lọc chỉ giữ lại voucher còn hạn
        List<VoucherInfo> validVouchers = vouchers.stream()
                .filter(v -> LocalDate.parse(v.expiryDate()).isAfter(LocalDate.now()))
                .toList();

        if (validVouchers.isEmpty()) {
            return new CustomerVoucherResponse(true, List.of(),
                    "Khách hàng " + customerId + " có voucher nhưng tất cả đã hết hạn sử dụng.");
        }

        return new CustomerVoucherResponse(true, validVouchers,
                "Tìm thấy " + validVouchers.size() + " voucher còn hiệu lực cho khách hàng " + customerId + ".");
    }

    // ===== TOOL 2: Áp dụng voucher vào hóa đơn =====
    @Tool(description = "Áp dụng mã giảm giá (voucherCode) vào hóa đơn đặt phòng (invoiceId) "
            + "để cập nhật giá tiền trong hệ thống. Chỉ được gọi sau khi đã xác định được "
            + "mã voucher tốt nhất từ kết quả của getCustomerVouchers.")
    public ApplyVoucherResponse applyVoucherToInvoice(String invoiceId, String voucherCode) {
        // Validation phòng thủ
        if (invoiceId == null || invoiceId.isBlank()) {
            return new ApplyVoucherResponse(false, "Lỗi: Thiếu mã hóa đơn (invoiceId).", 0, 0);
        }
        if (voucherCode == null || voucherCode.isBlank()) {
            return new ApplyVoucherResponse(false, "Lỗi: Thiếu mã voucher (voucherCode).", 0, 0);
        }

        // Kiểm tra hóa đơn tồn tại
        Double originalPrice = INVOICE_PRICES.get(invoiceId.toUpperCase());
        if (originalPrice == null) {
            return new ApplyVoucherResponse(false,
                    "Lỗi: Không tìm thấy hóa đơn mã " + invoiceId + " trong hệ thống.", 0, 0);
        }

        // Kiểm tra hóa đơn đã thanh toán chưa
        Boolean isPaid = INVOICE_PAID.getOrDefault(invoiceId.toUpperCase(), false);
        if (isPaid) {
            return new ApplyVoucherResponse(false,
                    "Lỗi: Hóa đơn " + invoiceId + " đã được thanh toán trước đó. Không thể áp dụng voucher.", originalPrice, originalPrice);
        }

        // Tìm voucher trong toàn bộ dữ liệu để lấy discount
        int discountPercent = CUSTOMER_VOUCHERS.values().stream()
                .flatMap(List::stream)
                .filter(v -> v.voucherCode().equalsIgnoreCase(voucherCode))
                .filter(v -> LocalDate.parse(v.expiryDate()).isAfter(LocalDate.now()))
                .findFirst()
                .map(VoucherInfo::discountPercent)
                .orElse(-1);

        if (discountPercent == -1) {
            return new ApplyVoucherResponse(false,
                    "Lỗi: Mã voucher " + voucherCode + " không hợp lệ hoặc đã hết hạn.", originalPrice, originalPrice);
        }

        // Tính toán giá sau giảm
        double discountedPrice = originalPrice * (1 - discountPercent / 100.0);

        return new ApplyVoucherResponse(true,
                "Áp dụng voucher %s (giảm %d%%) vào hóa đơn %s thành công! Giá gốc: %.0f VND → Giá sau giảm: %.0f VND."
                        .formatted(voucherCode, discountPercent, invoiceId, originalPrice, discountedPrice),
                originalPrice, discountedPrice);
    }
}
