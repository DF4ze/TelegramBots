package fr.ses10doigts.telegrambots.model;

/**
 * Identité d'un bot, telle que renvoyée par {@code getMe} (prouve aussi que le token est accepté).
 *
 * @param id       identifiant Telegram du bot
 * @param username nom d'utilisateur sans « @ » (sert à construire {@code https://t.me/<username>?start=...})
 */
public record TelegramBotInfo(Long id, String username) {
}
