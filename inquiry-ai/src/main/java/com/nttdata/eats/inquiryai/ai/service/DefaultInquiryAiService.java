package com.nttdata.eats.inquiryai.ai.service;

import com.nttdata.eats.inquiryai.ai.dto.InquiryRequest;
import com.nttdata.eats.inquiryai.ai.dto.InquiryResponse;
import com.nttdata.eats.inquiryai.ai.dto.InquiryConversationContext;
import com.nttdata.eats.inquiryai.ai.exception.AiInquiryException;
import com.nttdata.eats.inquiryai.bedrock.BedrockClient;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.document.Document;
import software.amazon.awssdk.services.bedrockruntime.model.ContentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ConversationRole;
import software.amazon.awssdk.services.bedrockruntime.model.Message;
import software.amazon.awssdk.services.bedrockruntime.model.ToolResultBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ToolResultContentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ToolUseBlock;

/** Bedrock Converse Tool useループによる問い合わせAIサービス。 */
@Service
public class DefaultInquiryAiService implements InquiryAiService {

    private static final Logger log = LoggerFactory.getLogger(DefaultInquiryAiService.class);
    private static final String MSG_AI_001 = "MSG-AI-001";
    private static final String MSG_AI_002 = "MSG-AI-002";
    private static final String MSG_AI_003 = "MSG-AI-003";
    private static final String SAFE_FALLBACK = "申し訳ございません。現在サポート対応中です。";
    private static final List<String> ABNORMAL_STOP_REASONS = List.of(
            "content_filtered", "guardrail_intervened", "max_tokens");

    private final ExecutorService invokeExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final BedrockClient bedrockClient;
    private final InputGuardService inputGuardService;
    private final OrderInfoClient orderInfoClient;
    private final FinalAnswerGuard finalAnswerGuard = new FinalAnswerGuard();
    private final int invokeTimeoutSeconds;
    private final int requestTimeoutSeconds;
    private final int maxToolRounds;

    @Autowired
    public DefaultInquiryAiService(
            BedrockClient bedrockClient,
            InputGuardService inputGuardService,
            OrderInfoClient orderInfoClient,
            @Value("${BEDROCK_TIMEOUT_SECONDS:12}") int invokeTimeoutSeconds,
            @Value("${BEDROCK_REQUEST_TIMEOUT_SECONDS:27}") int requestTimeoutSeconds,
            @Value("${BEDROCK_MAX_TOOL_ROUNDS:8}") int maxToolRounds) {
        this.bedrockClient = bedrockClient;
        this.inputGuardService = inputGuardService;
        this.orderInfoClient = orderInfoClient;
        this.invokeTimeoutSeconds = invokeTimeoutSeconds;
        this.requestTimeoutSeconds = requestTimeoutSeconds;
        this.maxToolRounds = maxToolRounds;
    }

    DefaultInquiryAiService(
            BedrockClient bedrockClient,
            InputGuardService inputGuardService,
            OrderInfoClient orderInfoClient) {
        this(bedrockClient, inputGuardService, orderInfoClient, 3, 3, 8);
    }

    @Override
    public InquiryResponse ask(InquiryRequest request, String authorizationHeader) {

        log.info(
            "context resolvedOrderId={}", 
            request.context() == null 
                ? null 
                : request.context().resolvedOrderId());


        long startNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();
        boolean prohibited = inputGuardService.isProhibited(request.question());
        log.info("event=inquiry_request traceId={} screeningResult={} inputLength={}",
                traceId, prohibited ? "blocked" : "allowed", request.question().length());

        if (prohibited) {
            AiInquiryException exception = new AiInquiryException(
                    AiInquiryException.ErrorType.PROHIBITED_INPUT,
                    MSG_AI_002,
                    "その質問にはお答えできません。");
            logFailure(exception.getErrorType(), traceId, startNanos, null);
            throw exception;
        }

        try {
            long requestDeadlineNanos = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(requestTimeoutSeconds);
            List<Message> messages = new ArrayList<>();
            ToolExecutionContext toolContext = new ToolExecutionContext(request);
            boolean answerRetryUsed = false;
            messages.add(Message.builder()
                    .role(ConversationRole.USER)
                    .content(ContentBlock.fromText(buildUserMessage(request)))
                    .build());

            for (int round = 1; round <= maxToolRounds; round++) {
                BedrockClient.ConverseTurn turn = converseWithTimeout(messages, requestDeadlineNanos);
                log.info("event=bedrock_turn traceId={} round={} bedrockStatus={} toolCount={}",
                        traceId, round, turn.stopReason(), turn.toolUses().size());

                if (ABNORMAL_STOP_REASONS.contains(turn.stopReason())) {
                    return new InquiryResponse(MSG_AI_003, SAFE_FALLBACK, toolContext.toContext());
                }
                messages.add(turn.assistantMessage());
                if (turn.toolUses().isEmpty()) {
                    if (turn.text() == null || turn.text().isBlank()) {
                        return new InquiryResponse(MSG_AI_003, SAFE_FALLBACK, toolContext.toContext());
                    }
                    if (finalAnswerGuard.containsInternalSyntax(turn.text())) {
                        log.warn("event=final_answer_guard traceId={} retryCount={}",
                                traceId, answerRetryUsed ? 1 : 0);
                        if (answerRetryUsed || round == maxToolRounds) {
                            return new InquiryResponse(
                                    MSG_AI_003, SAFE_FALLBACK, toolContext.toContext());
                        }
                        answerRetryUsed = true;
                        messages.add(Message.builder()
                                .role(ConversationRole.USER)
                                .content(ContentBlock.fromText(
                                        "内部ツール構文やツール名を含めず、利用者向けの日本語回答だけを返してください。"))
                                .build());
                        continue;
                    }
                    log.info("event=inquiry_completed traceId={} messageId={} totalElapsedMs={}",
                            traceId, MSG_AI_003, elapsedMillis(startNanos));
                    return new InquiryResponse(MSG_AI_003, turn.text(), toolContext.toContext());
                }
                messages.add(buildToolResultMessage(
                    turn.toolUses(), authorizationHeader, traceId, toolContext));
            }

            log.warn("event=tool_loop_limit traceId={} maxToolRounds={}", traceId, maxToolRounds);
            return new InquiryResponse(MSG_AI_003, SAFE_FALLBACK, toolContext.toContext());
        } catch (AiInquiryException exception) {
            logFailure(exception.getErrorType(), traceId, startNanos, exception);
            throw exception;
        } catch (Exception exception) {
            logFailure(AiInquiryException.ErrorType.BEDROCK_FAILURE, traceId, startNanos, exception);
            throw new AiInquiryException(
                    AiInquiryException.ErrorType.BEDROCK_FAILURE,
                    MSG_AI_001,
                    SAFE_FALLBACK,
                    exception);
        }
    }

    private Message buildToolResultMessage(
            List<ToolUseBlock> toolUses,
            String authorizationHeader,
            String traceId,
            ToolExecutionContext toolContext) {
        List<ContentBlock> results = toolUses.stream()
                .map(toolUse -> ContentBlock.fromToolResult(ToolResultBlock.builder()
                        .toolUseId(toolUse.toolUseId())
                        .content(ToolResultContentBlock.builder()
                                .json(executeTool(
                                    toolUse, authorizationHeader, traceId, toolContext))
                                .build())
                        .build()))
                .toList();
        return Message.builder().role(ConversationRole.USER).content(results).build();
    }

    private Document executeTool(
            ToolUseBlock toolUse,
            String authorizationHeader,
            String traceId,
            ToolExecutionContext toolContext) {
        log.info("event=tool_execute traceId={} tool={}", traceId, toolUse.name());
        return switch (toolUse.name()) {
            // case "get_my_recent_orders" -> getRecentOrders(
            //     toolUse.input(), authorizationHeader, toolContext);
            case "get_my_recent_orders" -> {

                log.info(
                    "tool={} selectedOrderId={}",
                    toolUse.name(),
                    toolContext.selectedOrderId());

                
                yield getRecentOrders(
                    toolUse.input(),
                    authorizationHeader,
                    toolContext);
            }
            // case "get_order_detail" -> getOrderStatus(
            //     toolUse.input(), authorizationHeader, toolContext);
            case "get_order_detail" -> {

                log.info(
                    "tool={} selectedOrderId={}",
                    toolUse.name(),
                    toolContext.selectedOrderId());

                yield getOrderStatus(
                    toolUse.input(),
                    authorizationHeader,
                    toolContext);
            }
            case "escalate_to_human" -> toolContext.canEscalate()
                ? escalate(toolUse.input(), traceId)
                : toolError("対象注文の確定後に実データ取得が失敗した場合だけ人手確認を受け付けます。");
            default -> Document.fromMap(Map.of(
                    "status", Document.fromString("error"),
                    "message", Document.fromString("未対応のツールです。")));
        };
    }

    private Document getRecentOrders(
            Document input,
            String authorizationHeader,
            ToolExecutionContext toolContext) {
        if (!hasAuthorization(authorizationHeader)) {
            return authenticationRequired();
        }
        Document result = sanitize(orderInfoClient.getRecentOrders(
                readInt(input, "limit", 3), authorizationHeader));
        toolContext.registerRecentOrders(result);
        return result;
    }




    private Document appendDelayReason(Document result) {

        if (result == null || !result.isMap()) {
            return result;
        }

        Map<String, Document> map =
                new LinkedHashMap<>(result.asMap());

        String status = map.containsKey("status")
                ? map.get("status").asString()
                : null;

        String delayReason = null;

        if ("STORE_ACCEPTED".equals(status)) {
            delayReason = "店舗混雑により処理が遅れています。";
        } else if ("READY_FOR_PICKUP".equals(status)) {
            delayReason = "配達員の割り当て待ちです。";
        } else if ("DELIVERING".equals(status)) {
            delayReason = "交通状況等の影響で遅延しています。";
        }

        if (delayReason != null) {
            map.put(
                    "delayReason",
                    Document.fromString(delayReason));
        }

        return Document.fromMap(map);
    }

        private String estimateDelayReason(
        String status,
        String orderedAt) {

        if (status == null) {
            return null;
        }

        long elapsedMinutes = 0;

        try {

            if (orderedAt != null) {

                elapsedMinutes =
                        java.time.Duration.between(
                                java.time.OffsetDateTime.parse(orderedAt),
                                java.time.OffsetDateTime.now())
                                .toMinutes();
            }

        } catch (Exception ignored) {
        }

        switch (status) {

            case "STORE_ACCEPTED":

                if (elapsedMinutes >= 30) {
                    return "店舗が混雑しており受付処理が通常より長引いています。";
                }

                break;

            case "READY_FOR_PICKUP":

                if (elapsedMinutes >= 20) {
                    return "配達員の割り当て待ちにより出発が遅れています。";
                }

                break;

            case "DELIVERING":

                if (elapsedMinutes >= 60) {
                    return "交通状況や配送状況の影響により到着が遅れています。";
                }

                break;

            default:
                break;
        }

        return null;
    }

    private String readString(
        Map<String, Document> map,
        String key) {

        Document value = map.get(key);

        if (value == null || !value.isString()) {
            return null;
        }

        return value.asString();
    }

    private Document getOrderStatus(
            Document input,
            String authorizationHeader,
            ToolExecutionContext toolContext) {
        String orderId = requireString(input, "orderId");
        if (!hasAuthorization(authorizationHeader)) {
            return authenticationRequired();
        }
        if (!toolContext.permits(orderId)) {
            return orderSelectionRequired();
        }
        Document result = sanitize(orderInfoClient.getOrderStatus(orderId, authorizationHeader));
        result = appendDelayReason(result);
        toolContext.recordRetrievalResult(result);
        return result;
    }



    private Document sanitize(Document result) {
        return inputGuardService.sanitizeUntrustedToolResult(result);
    }

    private boolean hasAuthorization(String authorizationHeader) {
        return authorizationHeader != null
                && authorizationHeader.regionMatches(true, 0, "Bearer ", 0, 7)
                && authorizationHeader.substring(7).trim().length() > 0;
    }

    private Document authenticationRequired() {
        return toolError("認証を確認できないため、注文・店舗情報を照会できません。");
    }

    private Document orderSelectionRequired() {
        return toolError("対象注文を特定できません。本人の注文候補を提示し、利用者に注文を選んでもらってください。");
    }

    private Document toolError(String message) {
        return Document.fromMap(Map.of(
                "status", Document.fromString("error"),
                "message", Document.fromString(message)));
    }

    private Document escalate(Document input, String traceId) {
        String reason = requireString(input, "reason");
        String receiptNumber = "ESC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.warn("event=escalate traceId={} receiptNumber={} reasonLength={}", traceId, receiptNumber, reason.length());
        return Document.fromMap(Map.of(
                "status", Document.fromString("accepted"),
                "receiptNumber", Document.fromString(receiptNumber),
                "message", Document.fromString(
                        "人手確認が必要な内容として受付番号を発行しました。"
                                + "担当者への通知・割当や返金・キャンセル処理は行っていません。")));
    }

    private static final class ToolExecutionContext {

        private final String question;
        private final String explicitOrderId;
        private final InquiryConversationContext incomingContext;
        private final OrderTargetResolver resolver = new OrderTargetResolver();
        private String selectedOrderId;
        private OrderTargetResolver.Resolution resolution;
        private boolean retrievalFailed;

        // private ToolExecutionContext(InquiryRequest request) {
        //     question = request.question();
        //     explicitOrderId = request.orderId();
        //     incomingContext = request.context();
        //     resolution = resolver.resolve(question, explicitOrderId, incomingContext, null);
        //     selectedOrderId = resolution.orderId();
        // }


        private ToolExecutionContext(InquiryRequest request) {
            question = request.question();
            explicitOrderId = request.orderId();
            incomingContext = request.context();


            log.info("question={}", request.question());

            log.info("incomingContext={}", incomingContext);

            if (incomingContext != null) {
                log.info(
                    "candidateCount={}",
                    incomingContext.candidates() == null
                        ? null
                        : incomingContext.candidates().size());
            }



            resolution = resolver.resolve(
                question,
                explicitOrderId,
                incomingContext,
                null);

            selectedOrderId = resolution.orderId();
        }


        private void registerRecentOrders(Document result) {
            resolution = resolver.resolve(question, explicitOrderId, incomingContext, result);
            selectedOrderId = resolution.orderId();
        }


        private String selectedOrderId() {
           return selectedOrderId;
        }


        private boolean permits(String orderId) {
            return selectedOrderId != null
                    && selectedOrderId.equals(orderId);
        }

        private void recordRetrievalResult(Document result) {
            retrievalFailed = result == null
                    || !result.isMap()
                    || result.asMap().isEmpty()
                    || result.asMap().containsKey("message")
                            && result.asMap().containsKey("status")
                            && "error".equals(result.asMap().get("status").asString());
        }
        
        private boolean canEscalate() {
            return selectedOrderId != null && retrievalFailed;
        }

        private InquiryConversationContext toContext() {
            if (resolution != null) {
                return resolution.toContext();
            }
            if (incomingContext != null) {
                return new InquiryConversationContext(
                        selectedOrderId,
                        incomingContext.candidates(),
                        incomingContext.lastIntent());
            }
            return new InquiryConversationContext(selectedOrderId, List.of(), null);
        }
    }

    // private String buildUserMessage(InquiryRequest request) {
    //     if (request.orderId() == null || request.orderId().isBlank()) {
    //         return request.question();
    //     }
    //     return "対象注文ID: " + request.orderId() + "\n問い合わせ: " + request.question();
    // }

    // private String buildUserMessage(InquiryRequest request) {

    //     StringBuilder sb = new StringBuilder();

    //     InquiryConversationContext context =request.context();

    //     if (context != null && context.resolvedOrderId() != null) {
    //         sb.append("前回特定済み注文ID: ")
    //         .append(context.resolvedOrderId())
    //         .append("\n");
    //     }

    //     if (request.orderId() != null && !request.orderId().isBlank()) {
    //         sb.append("対象注文ID: ")
    //         .append(request.orderId())
    //         .append("\n");
    //     }

    //     sb.append("問い合わせ: ")
    //     .append(request.question());

    //     return sb.toString();
    // }

    private String buildUserMessage(InquiryRequest request) {

        StringBuilder sb = new StringBuilder();

        InquiryConversationContext context = request.context();

        if (context != null) {

            if (context.resolvedOrderId() != null) {
                sb.append("確定済み注文ID: ")
                .append(context.resolvedOrderId())
                .append("\n");
            }

            if (context.lastIntent() != null) {
                sb.append("前回問い合わせ種別: ")
                .append(context.lastIntent())
                .append("\n");
            }

            if (request.question().matches("^\\d+$")) {

                sb.append(
                    "利用者は前回提示した注文候補の番号を選択しています。")
                .append("\n");

                sb.append(
                    "これは新しい問い合わせではありません。")
                .append("\n");

                sb.append(
                    "選択された注文について処理を続行してください。")
                .append("\n");
            }
        }

        sb.append("問い合わせ: ")
        .append(request.question());

        return sb.toString();
    }




    private BedrockClient.ConverseTurn converseWithTimeout(
            List<Message> messages, long requestDeadlineNanos) {
        long remainingNanos = requestDeadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) {
            throw timeoutException(new TimeoutException("AI inquiry request deadline exceeded"));
        }
        Future<BedrockClient.ConverseTurn> future = CompletableFuture.supplyAsync(
                () -> bedrockClient.converse(List.copyOf(messages)), invokeExecutor);
        try {
            return future.get(
                    Math.min(TimeUnit.SECONDS.toNanos(invokeTimeoutSeconds), remainingNanos),
                    TimeUnit.NANOSECONDS);
        } catch (TimeoutException exception) {
            future.cancel(true);
            throw timeoutException(exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw timeoutException(exception);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof AiInquiryException aiInquiryException) {
                throw aiInquiryException;
            }
            throw new RuntimeException("Bedrock Converse failed", exception.getCause());
        }
    }

    private AiInquiryException timeoutException(Exception cause) {
        return new AiInquiryException(
                AiInquiryException.ErrorType.TIMEOUT, MSG_AI_001, SAFE_FALLBACK, cause);
    }

    private String requireString(Document input, String name) {
        if (input == null || !input.isMap()) {
            throw new IllegalArgumentException(name + " は必須です。");
        }
        Document value = input.asMap().get(name);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw new IllegalArgumentException(name + " は必須です。");
        }
        return value.asString();
    }

    private int readInt(Document input, String name, int defaultValue) {
        if (input == null || !input.isMap()) {
            return defaultValue;
        }
        Document value = input.asMap().get(name);
        if (value == null || !value.isNumber()) {
            return defaultValue;
        }
        return Math.clamp(value.asNumber().intValue(), 1, 10);
    }

    private void logFailure(
            AiInquiryException.ErrorType errorType,
            String traceId,
            long startNanos,
            Throwable exception) {
        log.warn("event=inquiry_failed traceId={} type={} elapsedMs={} bedrockErrorCode={}",
                traceId, errorType, elapsedMillis(startNanos), resolveBedrockErrorCode(exception));
    }

    private String resolveBedrockErrorCode(Throwable exception) {
        Throwable cursor = exception;
        while (cursor != null) {
            if (cursor instanceof AwsServiceException awsException) {
                if (awsException.awsErrorDetails() != null
                        && awsException.awsErrorDetails().errorCode() != null) {
                    return awsException.awsErrorDetails().errorCode();
                }
                return awsException.getClass().getSimpleName();
            }
            cursor = cursor.getCause();
        }
        return "UNAVAILABLE";
    }

    private long elapsedMillis(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    @PreDestroy
    public void close() {
        invokeExecutor.shutdownNow();
    }
}