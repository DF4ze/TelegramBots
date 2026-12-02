package fr.ses10doigts.telegrambots.service.bot;

import fr.ses10doigts.telegrambots.configuration.TelegramBotProperties;
import fr.ses10doigts.telegrambots.configuration.TelegramProperties;
import fr.ses10doigts.telegrambots.model.TelegramBotStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelegramBotRegistrationManagerStatusTest {

    private static TelegramBotProperties bot(String id, boolean polling) {
        TelegramBotProperties bot = new TelegramBotProperties();
        bot.setId(id);
        bot.setToken("token-" + id);
        bot.setPollingEnabled(polling);
        return bot;
    }

    private static TelegramBotRegistrationManager manager(TelegramBotProperties... bots) {
        TelegramProperties properties = new TelegramProperties();
        properties.setEnabled(true);
        properties.setBots(List.of(bots));
        return new TelegramBotRegistrationManager(properties, new TelegramBotRegistry(properties), List.of());
    }

    @Test
    void botNeverRegisteredIsDownWhenPollingIsExpected() {
        TelegramBotStatus status = manager(bot("system", true)).getStatus("system");

        assertThat(status.registered()).isFalse();
        assertThat(status.running()).isFalse();
        assertThat(status.isPollingDown()).isTrue();
        assertThat(status.lastError()).isNull();
    }

    @Test
    void botWithoutPollingIsNotReportedDown() {
        TelegramBotStatus status = manager(bot("send-only", false)).getStatus("send-only");

        assertThat(status.pollingEnabled()).isFalse();
        assertThat(status.isPollingDown()).isFalse();
    }

    @Test
    void statusesCoverEveryConfiguredBot() {
        assertThat(manager(bot("system", true), bot("user", true)).getStatuses())
                .extracting(TelegramBotStatus::botId).containsExactlyInAnyOrder("system", "user");
    }

    @Test
    void unknownBotIsRejected() {
        assertThatThrownBy(() -> manager(bot("system", true)).getStatus("nope")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void statusNeverExposesTheToken() {
        assertThat(manager(bot("system", true)).getStatus("system").toString()).doesNotContain("token-system");
    }
}
