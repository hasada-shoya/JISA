package com.nttdata.eats.orderproxyai.bedrock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nttdata.eats.orderproxyai.ai.exception.AiOrderException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.ContentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ConversationRole;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseOutput;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseRequest;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseResponse;
import software.amazon.awssdk.services.bedrockruntime.model.Message;
import software.amazon.awssdk.services.bedrockruntime.model.StopReason;

class AwsBedrockClientTest {

    @Test
    void should_rejectResponse_whenStopReasonIsNotEndTurn() {
        BedrockRuntimeClient runtimeClient = mock(BedrockRuntimeClient.class);
        when(runtimeClient.converse(any(ConverseRequest.class))).thenReturn(response(StopReason.MAX_TOKENS));
        AwsBedrockClient client = new AwsBedrockClient("test-model", 4096, runtimeClient);

        AiOrderException exception = assertThrows(
                AiOrderException.class,
                () -> client.invoke("候補を返してください"));

        assertEquals(AiOrderException.ErrorType.BEDROCK_FAILURE, exception.getErrorType());
    }

    @Test
    void should_returnText_whenStopReasonIsEndTurn() {
        BedrockRuntimeClient runtimeClient = mock(BedrockRuntimeClient.class);
        when(runtimeClient.converse(any(ConverseRequest.class))).thenReturn(response(StopReason.END_TURN));
        AwsBedrockClient client = new AwsBedrockClient("test-model", 4096, runtimeClient);

        assertEquals("{\"items\":[]}", client.invoke("候補を返してください"));

        ArgumentCaptor<ConverseRequest> requestCaptor = ArgumentCaptor.forClass(ConverseRequest.class);
        org.mockito.Mockito.verify(runtimeClient).converse(requestCaptor.capture());
        assertEquals(
            "adaptive",
            requestCaptor.getValue().additionalModelRequestFields().asMap()
                .get("thinking").asMap().get("type").asString());
    }

    private ConverseResponse response(StopReason stopReason) {
        Message message = Message.builder()
                .role(ConversationRole.ASSISTANT)
                .content(ContentBlock.fromText("{\"items\":[]}"))
                .build();
        return ConverseResponse.builder()
                .stopReason(stopReason)
                .output(ConverseOutput.builder().message(message).build())
                .build();
    }
}