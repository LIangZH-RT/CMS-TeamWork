package com.cmsteamwork.cms.publicapi.dto;

/**
 * 标签摘要（api-spec §4.7 {@code TagBrief}）：只给 {@code id}、{@code name}。
 *
 * <p>公开白名单（SRS §8.2）只允许标签 ID 与名称，{@code in_use} 与时间字段都不出现。
 */
public record TagBrief(Long id, String name) {
}
