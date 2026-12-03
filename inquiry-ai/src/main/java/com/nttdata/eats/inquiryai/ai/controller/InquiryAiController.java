package com.nttdata.eats.inquiryai.ai.controller;

import com.nttdata.eats.inquiryai.ai.dto.InquiryRequest;
import com.nttdata.eats.inquiryai.ai.dto.InquiryResponse;
import com.nttdata.eats.inquiryai.ai.service.InquiryAiService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * AI問合せコントローラー。
 * パス: /api/inquiry-ai/ask
 * ALB: InternalAlbInquiryAiRule, Priority 30
 */
@RestController
@RequestMapping("/api/inquiry-ai")
public class InquiryAiController {

    private final InquiryAiService inquiryAiService;

    public InquiryAiController(InquiryAiService inquiryAiService) {
        this.inquiryAiService = inquiryAiService;
    }

    /**
     * POST /api/inquiry-ai/ask - AI問合せ回答生成。
     * Bedrock に意図解析と回答生成を順次invoke。
     */
    @PostMapping("/ask")
    public ResponseEntity<InquiryResponse> ask(
            @Valid @RequestBody InquiryRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        return ResponseEntity.ok(inquiryAiService.ask(request, authorizationHeader));
    }
}
