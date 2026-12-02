package fr.ses10doigts.telegrambots.model;

/**
 * Santé du long polling d'un bot.
 *
 * @param botId          identifiant interne du bot
 * @param pollingEnabled {@code false} si le polling est désactivé pour ce bot (rien à surveiller)
 * @param registered     {@code true} si l'enregistrement auprès de Telegram a abouti
 * @param running        {@code true} si la session de polling tourne réellement à l'instant T
 * @param lastError      dernière erreur d'enregistrement (sans token), ou {@code null}
 */
public record TelegramBotStatus(String botId, boolean pollingEnabled, boolean registered, boolean running, String lastError) {

    /** Polling attendu mais non opérationnel (échec d'enregistrement ou session arrêtée). */
    public boolean isPollingDown() {
        return pollingEnabled && !running;
    }
}
