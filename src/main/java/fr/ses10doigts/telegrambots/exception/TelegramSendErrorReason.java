package fr.ses10doigts.telegrambots.exception;

/**
 * Cause d'un échec d'envoi Telegram, déduite du code HTTP et de la réponse de l'API.
 *
 * <p>{@link #isRetryable()} indique si réessayer plus tard a un sens ; une cause non
 * retryable est <b>terminale</b> pour ce destinataire (ou pour ce bot).</p>
 */
public enum TelegramSendErrorReason {

    /** 401 : token du bot rejeté (révoqué, erroné). Terminal pour le bot. */
    UNAUTHORIZED(false),

    /** 403 : le destinataire a bloqué le bot, l'a quitté ou n'a jamais démarré la conversation. Terminal pour ce chat. */
    BOT_BLOCKED(false),

    /** 400 « chat not found » ou 404 : le chat n'existe pas ou plus. Terminal pour ce chat. */
    CHAT_NOT_FOUND(false),

    /** Autre 400 : requête refusée (texte invalide, trop long, parse mode...). Terminal pour ce message. */
    BAD_REQUEST(false),

    /** 429 : limite de débit ; {@link TelegramSendException#getRetryAfterSeconds()} donne le délai demandé. Temporaire. */
    RATE_LIMITED(true),

    /** Réseau, délai dépassé, 5xx : Telegram injoignable. Temporaire. */
    UNAVAILABLE(true),

    /** Toute autre erreur. Traitée comme temporaire par prudence. */
    UNKNOWN(true);

    private final boolean retryable;

    TelegramSendErrorReason(boolean retryable) {
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
