package fr.ses10doigts.telegrambots.exception;

/**
 * Levée par les méthodes {@code *OrThrow} de {@code TelegramSender} lorsqu'un appel Telegram échoue.
 *
 * <p>Contrairement aux méthodes d'envoi « classiques » (qui journalisent et renvoient {@code null}),
 * l'appelant peut ici distinguer un échec terminal (bot bloqué, token rejeté...) d'un échec
 * temporaire (réseau, limite de débit) et choisir de réessayer ou non. Le message ne contient jamais
 * le token du bot.</p>
 */
public class TelegramSendException extends RuntimeException {

    private final TelegramSendErrorReason reason;
    private final Integer httpStatus;
    private final Integer retryAfterSeconds;

    public TelegramSendException(TelegramSendErrorReason reason, Integer httpStatus, Integer retryAfterSeconds,
                                 String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.httpStatus = httpStatus;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public TelegramSendErrorReason getReason() {
        return reason;
    }

    /** Code HTTP / d'erreur Telegram, ou {@code null} pour une erreur sans réponse (réseau). */
    public Integer getHttpStatus() {
        return httpStatus;
    }

    /** Délai demandé par Telegram avant de réessayer (429), ou {@code null}. */
    public Integer getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    public boolean isRetryable() {
        return reason.isRetryable();
    }
}
