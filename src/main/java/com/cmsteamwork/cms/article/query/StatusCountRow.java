package com.cmsteamwork.cms.article.query;

/** 按状态分组计数的一行（#32 复用同一套归属与筛选条件，X-ISO-03）。 */
public class StatusCountRow {

    private String status;
    private Long total;

    public String getStatus() { return status; }

    public void setStatus(String status) { this.status = status; }

    public Long getTotal() { return total; }

    public void setTotal(Long total) { this.total = total; }
}
