package com.cmsteamwork.cms.article.dto;

import java.time.LocalDateTime;

/** 最近一次下架（api-spec §4.10）：原因、操作人、操作时间；从未下架时为 {@code null}。 */
public record LatestUnpublishView(String reason, ActorView operator, LocalDateTime operatedAt) {
}
