package com.nttdata.eats.orderproxyai.mandate;

import com.nttdata.eats.orderproxyai.mandate.AiOrderDtos.ExecuteRequest;
import com.nttdata.eats.orderproxyai.mandate.AiOrderDtos.ExecuteResponse;
import com.nttdata.eats.orderproxyai.mandate.AiOrderDtos.MandateResponse;
import com.nttdata.eats.orderproxyai.mandate.AiOrderDtos.CandidateRequest;
import com.nttdata.eats.orderproxyai.mandate.AiOrderDtos.CandidateResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** AP2概念準拠のMandate照会と承認済み注文実行API。 */
@RestController
@RequestMapping("/api/ai/order")
public class AiOrderMandateController {

    private final AiOrderMandateService mandateService;

    public AiOrderMandateController(AiOrderMandateService mandateService) {
        this.mandateService = mandateService;
    }

    @GetMapping("/mandate")
    public ResponseEntity<MandateResponse> getMandate(Authentication authentication) {
        return ResponseEntity.ok(mandateService.getMandate(authentication.getName()));
    }

    @PostMapping("/execute")
    public ResponseEntity<ExecuteResponse> execute(
            Authentication authentication,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader,
            @Valid @RequestBody ExecuteRequest request) {
        return ResponseEntity.ok(mandateService.execute(
                authentication.getName(),
                authorizationHeader,
                request.candidateId(),
                request.approved()));
    }

    @PostMapping("/candidates")
    public ResponseEntity<CandidateResponse> createCandidate(
            Authentication authentication,
            @Valid @RequestBody CandidateRequest request) {
        return ResponseEntity.ok(mandateService.createCandidate(authentication.getName(), request));
    }
}