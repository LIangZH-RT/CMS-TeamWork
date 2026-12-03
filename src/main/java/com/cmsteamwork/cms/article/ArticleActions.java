package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.article.enums.ArticleAction;

import java.util.ArrayList;
import java.util.List;

/**
 * 计算 {@code allowed_actions}（api-spec §4.10 / §4.11 的【补充】字段）。
 *
 * <p><b>这是界面提示，不是权限来源。</b>它与 SRS §4.5 权限矩阵逐格对齐，但真正的拒绝发生在
 * 服务端：权限闸（切面，404）→ 归属闸（SQL 条件，404）→ 状态闸（409）。
 * 即使前端把按钮全部放出来，越权请求仍然失败——这正是 TU-11 / TU-12 要证明的事。
 *
 * <p>两个容易漏的点：
 * <ul>
 *   <li>{@code DELETE} 只在「草稿且没有任何留痕」时出现（BR-DEL-001）：撤回过的草稿技术上仍是
 *       DRAFT，但删除会返回 40903，因此不能把它算作可删除；</li>
 *   <li>管理员只有审核三个动作，没有任何内容写入口（BR-007），所以这里不出现 EDIT / DELETE /
 *       SUBMIT / UPLOAD_MEDIA。</li>
 * </ul>
 */
final class ArticleActions {

    private ArticleActions() {
    }

    static List<String> of(String status, boolean readAll, boolean hasTrail) {
        List<ArticleAction> actions = new ArrayList<>(4);
        if (readAll) {
            switch (status) {
                case "PENDING_REVIEW" -> {
                    actions.add(ArticleAction.APPROVE);
                    actions.add(ArticleAction.REJECT);
                }
                case "PUBLISHED" -> actions.add(ArticleAction.UNPUBLISH);
                default -> {
                    // 管理员在其他状态下没有动作
                }
            }
        } else {
            switch (status) {
                case "DRAFT" -> {
                    actions.add(ArticleAction.EDIT);
                    if (!hasTrail) {
                        actions.add(ArticleAction.DELETE);
                    }
                    actions.add(ArticleAction.SUBMIT);
                    actions.add(ArticleAction.UPLOAD_MEDIA);
                }
                case "REJECTED", "UNPUBLISHED" -> {
                    actions.add(ArticleAction.EDIT);
                    actions.add(ArticleAction.SUBMIT);
                    actions.add(ArticleAction.UPLOAD_MEDIA);
                }
                case "SCHEDULED" -> {
                    actions.add(ArticleAction.WITHDRAW);
                    actions.add(ArticleAction.RESCHEDULE);
                }
                default -> {
                    // 待审核、已发布：归属编辑没有动作
                }
            }
        }
        return ArticleAction.ordered(actions);
    }
}
