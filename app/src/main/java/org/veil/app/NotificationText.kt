package org.veil.app

/** Text of a notification card: what to show, and what to compare to tell whether it is new. */
object NotificationText {
    private val labels = Regex("^(?:(?:unread notification|unread message|unread|status is \\w+)[.:]?\\s*)+", RegexOption.IGNORE_CASE)
    private val age = Regex("\\b\\d+\\s*(?:s|m|h|d|w|mo|yr?|(?:second|sec|minute|min|hour|hr|day|week|month|year)s?)\\b(?:\\s+ago)?", RegexOption.IGNORE_CASE)

    /** One line, without the screen-reader labels that disappear once an item has been read. */
    fun clean(raw: String) = raw.replace(Regex("\\s+"), " ").trim().replace(labels, "")

    /** Same for the same notification, however old it has become. */
    fun key(text: String) = text.replace(age, " ").lowercase().replace(Regex("[^\\p{L}]+"), " ").trim().take(120)
}
