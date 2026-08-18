package com.rhotels.crm.dto;

import java.util.List;

/** Kết quả trả về từ Tool getCustomerVouchers */
public record CustomerVoucherResponse(
    boolean isSuccess,
    List<VoucherInfo> vouchers,
    String message
) {}
