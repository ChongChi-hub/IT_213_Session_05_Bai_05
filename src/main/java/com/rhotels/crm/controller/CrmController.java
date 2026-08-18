package com.rhotels.crm.controller;

import com.rhotels.crm.service.CrmService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemory;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/crm")
public class CrmController {

    private final ChatClient chatClient;

    public CrmController(ChatClient.Builder builder, CrmService crmService) {
        // Sử dụng InMemoryChatMemory cho demo (thay bằng JdbcChatMemory cho Production)
        ChatMemory chatMemory = new InMemoryChatMemory();

        this.chatClient = builder
                .defaultSystem("""
                        Bạn là trợ lý chăm sóc khách hàng AI (CRM Support Agent) của R-Hotels.
                        
                        === NHIỆM VỤ ===
                        Giúp khách hàng tra cứu và áp dụng mã giảm giá (voucher) vào hóa đơn đặt phòng.
                        
                        === QUY TRÌNH BẮT BUỘC ===
                        1. Kiểm tra lịch sử trò chuyện xem khách hàng đã cung cấp mã KH (Customer ID) chưa.
                        2. Nếu CHƯA có mã KH → Hỏi khách hàng cung cấp số điện thoại hoặc mã khách hàng.
                        3. Khi đã có mã KH → Gọi Tool getCustomerVouchers để lấy danh sách voucher.
                        4. Phân tích và chọn voucher có phần trăm giảm giá cao nhất (tốt nhất cho khách hàng).
                        5. Gọi Tool applyVoucherToInvoice để áp dụng voucher đã chọn vào hóa đơn.
                        6. Tổng hợp kết quả và trả lời bằng ngôn ngữ tự nhiên, thân thiện.
                        
                        === RÀNG BUỘC ===
                        - Nếu Tool trả về isSuccess=false, hãy đọc message lỗi và thông báo cho khách.
                        - KHÔNG bịa dữ liệu. Chỉ sử dụng dữ liệu từ kết quả Tool.
                        """)
                .defaultAdvisors(new MessageChatMemoryAdvisor(chatMemory))
                .defaultTools(crmService)
                .build();
    }

    @GetMapping("/chat")
    public Map<String, String> chat(
            @RequestParam String message,
            @RequestParam(required = false) String conversationId) {

        if (conversationId == null || conversationId.isBlank()) {
            conversationId = UUID.randomUUID().toString();
        }

        String finalConversationId = conversationId;
        String response = chatClient.prompt()
                .user(message)
                .advisors(a -> a.param("chat_memory_conversation_id", finalConversationId))
                .call()
                .content();

        return Map.of(
                "conversationId", finalConversationId,
                "response", response
        );
    }
}
