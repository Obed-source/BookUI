package dev.bookui.api;

/** A loaded book. pages: numbered pages of the normal book; spreadPages: of the double page view. */
public record BookInfo(String id, String title, String author, int pages, int spreadPages) {
}
