package com.cmsteamwork.cms.media;

import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.media.dto.MediaAccessRow;
import com.cmsteamwork.cms.media.mapper.MediaFileMapper;
import org.springframework.stereotype.Component;

/**
 * 媒体访问判权的唯一入口（architecture §5.4，api-spec §10.2 / §10.3）。
 *
 * <p>判定规则（任何不满足一律抛 {@link ApiException#notFound()}，响应体与“资源不存在”逐字节一致）：
 * <ol>
 *   <li>媒体行不存在 → 404；</li>
 *   <li>归属文章不存在或已逻辑删除 → 404（INV-05：未发布 / 已删除内容的媒体不可匿名访问）；</li>
 *   <li>已关联（{@code linked_at != null}）且文章 {@code PUBLISHED} → 任何人可读（含匿名）；</li>
 *   <li>其余情况只有“归属作者本人”或“管理员”可读；匿名与他人 → 404。</li>
 * </ol>
 *
 * <p>当前请求身份来自 {@link CurrentUserHolder}（#29 / #43 是 OPTIONAL_AUTH：有会话即识别，匿名为 null）。
 * 这里不做任何缓存，每次实时查库（architecture §4.3、INV-05 的“立即”）。
 */
@Component
public class MediaAccessPolicy {

    private static final String PUBLISHED = "PUBLISHED";

    private final MediaFileMapper mediaFileMapper;

    public MediaAccessPolicy(MediaFileMapper mediaFileMapper) {
        this.mediaFileMapper = mediaFileMapper;
    }

    /**
     * 加载媒体并校验可读性；可读则返回该行（已带文章状态 / 作者 / mime 等），否则抛 404。
     */
    public MediaAccessRow loadAndCheckReadable(long mediaId) {
        MediaAccessRow row = mediaFileMapper.selectAccessRow(mediaId);
        if (row == null) {
            throw ApiException.notFound();
        }
        // 归属文章不存在或已逻辑删除 → 任何人均不可读
        if (row.getArticleStatus() == null || isDeleted(row.getArticleDeleted())) {
            throw ApiException.notFound();
        }
        boolean privileged = isPrivilegedReader(row.getArticleAuthorId());
        boolean linked = row.getLinkedAt() != null;
        boolean publicReadable = linked && PUBLISHED.equals(row.getArticleStatus());
        if (!publicReadable && !privileged) {
            throw ApiException.notFound();
        }
        return row;
    }

    private boolean isDeleted(Long articleDeleted) {
        return articleDeleted != null && articleDeleted != 0L;
    }

    private boolean isPrivilegedReader(Long articleAuthorId) {
        CurrentUser current = CurrentUserHolder.get();
        if (current == null) {
            return false;
        }
        if (current.isAdmin()) {
            return true;
        }
        return articleAuthorId != null && articleAuthorId == current.userId();
    }
}
