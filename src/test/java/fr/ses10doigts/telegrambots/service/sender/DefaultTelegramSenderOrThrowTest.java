package fr.ses10doigts.telegrambots.service.sender;

import fr.ses10doigts.telegrambots.configuration.TelegramRetryProperties;
import fr.ses10doigts.telegrambots.exception.TelegramSendErrorReason;
import fr.ses10doigts.telegrambots.exception.TelegramSendException;
import fr.ses10doigts.telegrambots.model.TelegramBotInfo;
import fr.ses10doigts.telegrambots.model.TelegramMessageReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.methods.GetMe;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.ResponseParameters;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DefaultTelegramSenderOrThrowTest {

    private TelegramClient client;
    private DefaultTelegramSender sender;

    @BeforeEach
    void setUp() {
        client = mock(TelegramClient.class);
        sender = new DefaultTelegramSender(client, new TelegramRetryProperties());
    }

    private static TelegramApiRequestException apiError(int code, String response, Integer retryAfter) {
        TelegramApiRequestException e = mock(TelegramApiRequestException.class);
        when(e.getErrorCode()).thenReturn(code);
        when(e.getApiResponse()).thenReturn(response);
        when(e.getMessage()).thenReturn("Error executing " + code + " " + response);
        if (retryAfter != null) {
            ResponseParameters parameters = mock(ResponseParameters.class);
            when(parameters.getRetryAfter()).thenReturn(retryAfter);
            when(e.getParameters()).thenReturn(parameters);
        }
        return e;
    }

    private TelegramSendException failWith(Exception cause) throws Exception {
        when(client.execute(any(SendMessage.class))).thenThrow(cause);
        return org.junit.jupiter.api.Assertions.assertThrows(TelegramSendException.class, () -> sender.sendMessageOrThrow(1L, "x"));
    }

    @Test
    void returnsReferenceOnSuccess() throws Exception {
        Message message = mock(Message.class);
        when(message.getChatId()).thenReturn(100L);
        when(message.getMessageId()).thenReturn(7);
        when(client.execute(any(SendMessage.class))).thenReturn(message);

        TelegramMessageReference reference = sender.sendMessageOrThrow(100L, "hello");

        assertThat(reference.getMessageId()).isEqualTo(7);
    }

    @Test
    void blockedBotIsTerminal() throws Exception {
        TelegramSendException e = failWith(apiError(403, "Forbidden: bot was blocked by the user", null));

        assertThat(e.getReason()).isEqualTo(TelegramSendErrorReason.BOT_BLOCKED);
        assertThat(e.isRetryable()).isFalse();
        assertThat(e.getHttpStatus()).isEqualTo(403);
    }

    @Test
    void rejectedTokenIsUnauthorized() throws Exception {
        TelegramSendException e = failWith(apiError(401, "Unauthorized", null));

        assertThat(e.getReason()).isEqualTo(TelegramSendErrorReason.UNAUTHORIZED);
        assertThat(e.isRetryable()).isFalse();
    }

    @Test
    void chatNotFoundIsTerminal() throws Exception {
        assertThat(failWith(apiError(400, "Bad Request: chat not found", null)).getReason())
                .isEqualTo(TelegramSendErrorReason.CHAT_NOT_FOUND);
    }

    @Test
    void otherBadRequestIsTerminalButDistinct() throws Exception {
        TelegramSendException e = failWith(apiError(400, "Bad Request: can't parse entities", null));

        assertThat(e.getReason()).isEqualTo(TelegramSendErrorReason.BAD_REQUEST);
        assertThat(e.isRetryable()).isFalse();
    }

    @Test
    void rateLimitIsRetryableAndCarriesRetryAfter() throws Exception {
        TelegramSendException e = failWith(apiError(429, "Too Many Requests: retry after 7", 7));

        assertThat(e.getReason()).isEqualTo(TelegramSendErrorReason.RATE_LIMITED);
        assertThat(e.isRetryable()).isTrue();
        assertThat(e.getRetryAfterSeconds()).isEqualTo(7);
    }

    @Test
    void serverErrorIsUnavailable() throws Exception {
        assertThat(failWith(apiError(502, "Bad Gateway", null)).getReason()).isEqualTo(TelegramSendErrorReason.UNAVAILABLE);
    }

    @Test
    void networkFailureIsUnavailableAndRetryable() throws Exception {
        TelegramSendException e = failWith(new TelegramApiException("connect timed out"));

        assertThat(e.getReason()).isEqualTo(TelegramSendErrorReason.UNAVAILABLE);
        assertThat(e.isRetryable()).isTrue();
        assertThat(e.getHttpStatus()).isNull();
    }

    @Test
    void exceptionNeverEchoesTheToken() throws Exception {
        TelegramSendException e = failWith(apiError(401, "Unauthorized", null));

        assertThat(e.getMessage()).doesNotContain("bot123456:").contains("UNAUTHORIZED");
    }

    @Test
    void legacySendStillReturnsNullInsteadOfThrowing() throws Exception {
        TelegramApiRequestException forbidden = apiError(403, "Forbidden", null);
        when(client.execute(any(SendMessage.class))).thenThrow(forbidden);

        assertThat(sender.sendMessageAndGetReference(1L, "x")).isNull();
    }

    @Test
    void longTextIsSplitAndFirstFailureStopsTheSend() throws Exception {
        Message message = mock(Message.class);
        when(message.getChatId()).thenReturn(1L);
        when(message.getMessageId()).thenReturn(1);
        TelegramApiRequestException forbidden = apiError(403, "Forbidden", null);
        when(client.execute(any(SendMessage.class))).thenReturn(message).thenThrow(forbidden);

        assertThatThrownBy(() -> sender.sendMessageOrThrow(1L, "a".repeat(9000)))
                .isInstanceOf(TelegramSendException.class);
        verify(client, times(2)).execute(any(SendMessage.class));
    }

    @Test
    void getBotInfoReturnsIdentity() throws Exception {
        User me = mock(User.class);
        when(me.getId()).thenReturn(42L);
        when(me.getUserName()).thenReturn("tradeio_bot");
        when(client.execute(any(GetMe.class))).thenReturn(me);

        assertThat(sender.getBotInfo()).isEqualTo(new TelegramBotInfo(42L, "tradeio_bot"));
    }

    @Test
    void getBotInfoReportsRejectedToken() throws Exception {
        TelegramApiRequestException unauthorized = apiError(401, "Unauthorized", null);
        when(client.execute(any(GetMe.class))).thenThrow(unauthorized);

        assertThatThrownBy(() -> sender.getBotInfo()).isInstanceOfSatisfying(TelegramSendException.class,
                e -> assertThat(e.getReason()).isEqualTo(TelegramSendErrorReason.UNAUTHORIZED));
    }
}
