package fr.ses10doigts.telegrambots.service.bot;

import fr.ses10doigts.telegrambots.configuration.TelegramBotProperties;
import fr.ses10doigts.telegrambots.configuration.TelegramProperties;
import fr.ses10doigts.telegrambots.configuration.TelegramRetryProperties;
import fr.ses10doigts.telegrambots.model.TelegramBotStatus;
import fr.ses10doigts.telegrambots.service.poller.TelegramPollingBotAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.telegram.telegrambots.longpolling.BotSession;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@RequiredArgsConstructor
public class TelegramBotRegistrationManager implements ApplicationListener<ContextRefreshedEvent>, AutoCloseable {

    private final TelegramProperties properties;
    private final TelegramBotRegistry botRegistry;
    private final List<TelegramPollingBotAdapter> pollingBots;
    
    private TelegramBotsLongPollingApplication botsApplication;
    private final AtomicBoolean initialized = new AtomicBoolean(false);
    private final Map<String, BotSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, String> registrationErrors = new ConcurrentHashMap<>();

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        if (!properties.isEnabled() || pollingBots.isEmpty()) {
            return;
        }
        if (!initialized.compareAndSet(false, true)) {
            log.debug("Telegram bot registration already initialized, skipping duplicate context refresh event");
            return;
        }

        botsApplication = new TelegramBotsLongPollingApplication();

        for (TelegramPollingBotAdapter bot : pollingBots) {
            String botId = bot.getBotId();
            TelegramBotProperties botProps = botRegistry.getRequiredBot(botId);
            TelegramRetryProperties retryProps = botProps.getRetry();

            registerBotWithRetry(bot, botId, retryProps);
        }
    }

    private void registerBotWithRetry(TelegramPollingBotAdapter bot, String botId, TelegramRetryProperties retryProps) {
        int maxAttempts = retryProps.isEnabled() ? Math.max(1, retryProps.getMaxAttempts()) : 1;
        int delaySeconds = retryProps.getDelaySeconds();

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                log.info("Registering bot '{}' (attempt {}/{})", botId, attempt, maxAttempts);
                BotSession session = botsApplication.registerBot(bot.getBotToken(), bot.getUpdatesConsumer());
                sessions.put(botId, session);
                registrationErrors.remove(botId);
                log.info("Bot '{}' registered successfully", botId);
                return;
            } catch (Exception e) {
                log.error("Failed to register bot '{}' on attempt {}/{}", botId, attempt, maxAttempts, e);
                registrationErrors.put(botId, e.getClass().getSimpleName());

                if (attempt < maxAttempts) {
                    long currentDelay = (long) delaySeconds * attempt * 1000L; // Délai qui s'allonge
                    log.info("Waiting {}ms before next attempt for bot '{}'", currentDelay, botId);
                    try {
                        Thread.sleep(currentDelay);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Interrupted during bot registration retry", ie);
                    }
                } else {
                    log.error("Bot '{}' could not be registered after {} attempts", botId, maxAttempts);
                }
            }
        }
    }

    /**
     * Santé du long polling d'un bot : enregistré, session réellement active, dernière erreur d'enregistrement
     * (nom de l'exception seulement : jamais de token).
     *
     * @throws IllegalArgumentException si le bot est inconnu
     */
    public TelegramBotStatus getStatus(String botId) {
        TelegramBotProperties bot = botRegistry.getRequiredBot(botId);
        BotSession session = sessions.get(botId);
        boolean registered = session != null;
        boolean running = registered && session.isRunning();
        return new TelegramBotStatus(botId, bot.isPollingEnabled(), registered, running, registrationErrors.get(botId));
    }

    /** Santé du polling de tous les bots configurés. */
    public List<TelegramBotStatus> getStatuses() {
        List<TelegramBotStatus> statuses = new ArrayList<>();
        for (TelegramBotProperties bot : botRegistry.getAllBots()) {
            statuses.add(getStatus(bot.getId()));
        }
        return statuses;
    }

    @Override
    public void close() throws Exception {
        if (botsApplication != null) {
            botsApplication.close();
        }
    }
}
