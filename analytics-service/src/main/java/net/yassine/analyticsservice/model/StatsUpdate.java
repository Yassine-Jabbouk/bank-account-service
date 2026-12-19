package net.yassine.analyticsservice.model;

/** Pushed to the dashboard each time Kafka Streams updates an indicator. kind = TOTAL or WINDOW. */
public record StatsUpdate(String kind, AccountStats stats) {
}
