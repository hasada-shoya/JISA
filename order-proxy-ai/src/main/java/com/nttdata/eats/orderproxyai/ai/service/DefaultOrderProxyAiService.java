package com.nttdata.eats.orderproxyai.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.orderproxyai.catalog.RdsCatalogReadClient;
import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyRequest;
import com.nttdata.eats.orderproxyai.ai.dto.OrderProxyResponse;
import com.nttdata.eats.orderproxyai.ai.exception.AiOrderException;
import com.nttdata.eats.orderproxyai.bedrock.BedrockClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 注文代行AIサービス実装。
 * TODO: REQ-009
 * 1. InputGuardService で禁止情報チェック
 * 2. Bedrock 意図解析 invoke（食べたい料理の意図抽出）
 * 3. Bedrock 候補生成 invoke
 * 4. API 仕様レスポンスへ整形
 */
@Service
public class DefaultOrderProxyAiService implements OrderProxyAiService {

    private static final Logger log = LoggerFactory.getLogger(DefaultOrderProxyAiService.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Pattern JSON_BLOCK_PATTERN = Pattern.compile("```(?:json)?\\s*(.*?)\\s*```", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final String SUCCESS_NOTE = "配達予定時間は注文確定後に確定します。";

    private final BedrockClient bedrockClient;
    private final InputGuardService inputGuardService;
    private final RdsCatalogReadClient rdsCatalogReadClient;

    public DefaultOrderProxyAiService(
            BedrockClient bedrockClient,
            InputGuardService inputGuardService,
            RdsCatalogReadClient rdsCatalogReadClient) {
        this.bedrockClient = bedrockClient;
        this.inputGuardService = inputGuardService;
        this.rdsCatalogReadClient = rdsCatalogReadClient;
    }

    /**
     * {@inheritDoc}
     * TODO: REQ-009 実装（現在はスタブ）
     */
    @Override
    public OrderProxyResponse generateCandidates(OrderProxyRequest request) {
        String userInput = request.userInput();
        log.info("event=order_proxy_ai_chat_start inputLength={}", userInput.length());

        // Step1: 禁止情報チェック
        if (inputGuardService.isProhibited(userInput)) {
            log.warn("event=order_proxy_ai_prohibited_input_detected inputLength={}", userInput.length());
            throw new AiOrderException(
                AiOrderException.ErrorType.PROHIBITED_INPUT,
                "MSG-AIO-001",
                "申し訳ございません。候補生成に失敗しました。"
            );
        }

        try {
            // Step2: Bedrock 意図解析
            String intentPrompt = buildIntentPrompt(userInput);
            String intentResult = bedrockClient.invoke(intentPrompt);
            String intentSummary = extractIntentSummary(intentResult);
            log.info("event=order_proxy_ai_intent_analyzed intent={}", intentSummary);

            List<RdsCatalogReadClient.CatalogMenuItem> menuItems = findCatalogMenuItems(userInput, intentSummary);
            if (menuItems.isEmpty()) {
                log.warn("event=order_proxy_ai_catalog_empty");
                throw menuNotFoundException();
            }
            String catalogContext = buildCatalogContext(menuItems);

            // Step3: Bedrock 候補生成
            String candidatePrompt = buildCandidatePrompt(userInput, intentSummary, catalogContext);
            String candidateResult = bedrockClient.invoke(candidatePrompt);
            List<OrderProxyResponse.OrderCandidate> candidates = parseCandidates(candidateResult, menuItems);
            if (candidates.isEmpty()) {
                log.warn("event=order_proxy_ai_no_candidates");
                throw menuNotFoundException();
            }
            log.info("event=order_proxy_ai_candidates_generated count={}", candidates.size());

            return new OrderProxyResponse(
                    "MSG-AIO-003",
                    "success",
                    candidates,
                    SUCCESS_NOTE,
                    Instant.now().toString());

        } catch (AiOrderException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("event=order_proxy_ai_bedrock_failure message={}", ex.getMessage(), ex);
            throw new AiOrderException(
                AiOrderException.ErrorType.BEDROCK_FAILURE,
                "MSG-AIO-001",
                "申し訳ございません。候補生成に失敗しました。",
                ex
            );
        }
    }

    private String buildIntentPrompt(String userInput) {
        return "次のユーザー入力を解析し、料理意図をJSONで返してください。"
                + "\\n出力例: {\"intent\":\"料理意図\",\"keywords\":[\"語\"],\"category\":\"分類\"}"
                + "\\nユーザー入力: " + userInput;
    }

    private String extractIntentSummary(String intentResult) {
        try {
            JsonNode root = OBJECT_MAPPER.readTree(extractJsonPayload(intentResult));
            if (root.hasNonNull("intent")) {
                return root.get("intent").asText();
            }
            return "unknown";
        } catch (Exception ex) {
            log.warn("event=order_proxy_ai_intent_parse_fallback reason={}", ex.getMessage());
            return "unknown";
        }
    }

    private String buildCandidatePrompt(String userInput, String intentSummary, String catalogContext) {
        return "次の入力内容から注文候補を最大10件JSONで返してください。"
                + "\\n必須キー: candidateId, menuId, menuName, quantity, unitPrice, estimatedSubtotal, restaurantId, restaurantName, restaurantAddress, estimatedTotalPrice"
                + "\\n候補配列は {\"candidates\":[...]} 形式で返してください。"
                + "\\n以下のRDS参照結果のみを使用し、IDは必ずその値を使ってください。"
                + "\\n" + catalogContext
                + "\\norder-proxy-ai は RDS 更新を行わず、注文確定時の更新は order-info 経由で行う前提です。"
                + "\\n意図: " + intentSummary
                + "\\nユーザー入力: " + userInput;
    }

    private List<RdsCatalogReadClient.CatalogMenuItem> findCatalogMenuItems(
            String userInput, String intentSummary) {
        String keyword = (intentSummary == null || "unknown".equalsIgnoreCase(intentSummary))
                ? userInput
                : intentSummary;
        List<RdsCatalogReadClient.CatalogMenuItem> menuItems = rdsCatalogReadClient.findActiveMenus(keyword, 20);
        if (menuItems.isEmpty() && keyword != null && !keyword.isBlank()) {
            menuItems = rdsCatalogReadClient.findActiveMenus("", 20);
        }
        return menuItems;
    }

    private String buildCatalogContext(List<RdsCatalogReadClient.CatalogMenuItem> menuItems) {
        StringBuilder sb = new StringBuilder("catalog:\n");
        for (RdsCatalogReadClient.CatalogMenuItem item : menuItems) {
            sb.append("- menuId=").append(item.menuId())
                    .append(", menuName=").append(item.menuName())
                    .append(", unitPrice=").append(item.unitPrice())
                    .append(", restaurantId=").append(item.restaurantId())
                    .append(", restaurantName=").append(item.restaurantName())
                    .append(", restaurantAddress=").append(item.restaurantAddress())
                    .append("\\n");
        }
        return sb.toString();
    }

        private List<OrderProxyResponse.OrderCandidate> parseCandidates(
            String candidateResult,
            List<RdsCatalogReadClient.CatalogMenuItem> menuItems) throws Exception {
        JsonNode root = OBJECT_MAPPER.readTree(extractJsonPayload(candidateResult));
        JsonNode candidatesNode = root.isArray() ? root : root.path("candidates");
        if (!candidatesNode.isArray()) {
            return List.of();
        }

        List<OrderProxyResponse.OrderCandidate> candidates = new ArrayList<>();
        int index = 1;
        for (JsonNode node : candidatesNode) {
            if (candidates.size() >= 10) {
                break;
            }
            String menuName = textOrNull(node, "menuName");
            if (menuName == null || menuName.isBlank()) {
                continue;
            }
                String menuId = textOrNull(node, "menuId");
                String restaurantId = textOrNull(node, "restaurantId");
                RdsCatalogReadClient.CatalogMenuItem catalogItem = menuItems.stream()
                    .filter(item -> item.menuId().equals(menuId)
                        && item.restaurantId().equals(restaurantId))
                    .findFirst()
                    .orElse(null);
                if (catalogItem == null) {
                log.warn("event=order_proxy_ai_invalid_catalog_id menuId={} restaurantId={}", menuId, restaurantId);
                continue;
                }
            int quantity = positiveIntOrDefault(node, "quantity", 1);
                double unitPrice = catalogItem.unitPrice();
                double estimatedSubtotal = unitPrice * quantity;

            candidates.add(new OrderProxyResponse.OrderCandidate(
                    textOrDefault(node, "candidateId", "CAND-" + Instant.now().toEpochMilli() + "-" + index),
                    catalogItem.menuId(),
                    catalogItem.menuName(),
                    quantity,
                    unitPrice,
                    estimatedSubtotal,
                    catalogItem.restaurantId(),
                    catalogItem.restaurantName(),
                    catalogItem.restaurantAddress(),
                    estimatedSubtotal));
            index++;
        }
        return candidates;
    }

    private AiOrderException menuNotFoundException() {
        return new AiOrderException(
                AiOrderException.ErrorType.MENU_NOT_FOUND,
                "MSG-AIO-002",
                "該当するメニューが見つかりませんでした。");
    }

    private String extractJsonPayload(String rawResult) {
        String trimmed = rawResult == null ? "" : rawResult.trim();
        Matcher matcher = JSON_BLOCK_PATTERN.matcher(trimmed);
        String candidate = matcher.find() ? matcher.group(1).trim() : trimmed;

        int objectStart = candidate.indexOf('{');
        int arrayStart = candidate.indexOf('[');
        int start;
        if (objectStart < 0) {
            start = arrayStart;
        } else if (arrayStart < 0) {
            start = objectStart;
        } else {
            start = Math.min(objectStart, arrayStart);
        }
        int end = Math.max(candidate.lastIndexOf('}'), candidate.lastIndexOf(']'));
        if (start >= 0 && end > start) {
            return candidate.substring(start, end + 1);
        }
        throw new AiOrderException(
                AiOrderException.ErrorType.BEDROCK_FAILURE,
                "MSG-AIO-001",
                "申し訳ございません。候補生成に失敗しました。");
    }

    private String textOrDefault(JsonNode node, String field, String fallback) {
        String value = textOrNull(node, field);
        return value == null || value.isBlank() ? fallback : value;
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.asText();
    }

    private int positiveIntOrDefault(JsonNode node, String field, int fallback) {
        JsonNode value = node.get(field);
        if (value == null || !value.canConvertToInt()) {
            return fallback;
        }
        int parsed = value.asInt();
        return parsed > 0 ? parsed : fallback;
    }

    private double positiveDoubleOrDefault(JsonNode node, String field, double fallback) {
        JsonNode value = node.get(field);
        if (value == null || !value.isNumber()) {
            return fallback;
        }
        double parsed = value.asDouble();
        return parsed >= 0d ? parsed : fallback;
    }
}
