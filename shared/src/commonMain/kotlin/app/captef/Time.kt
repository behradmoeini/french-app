package app.captef

/** Milliseconds since 1970-01-01T00:00Z. */
expect fun nowMillis(): Long

/** Offset of the device's local time zone from UTC at [atMs], in milliseconds. */
expect fun utcOffsetMillis(atMs: Long): Long
