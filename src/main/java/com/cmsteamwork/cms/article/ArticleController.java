package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.article.dto.ArticleCreateRequest;
import com.cmsteamwork.cms.article.dto.ArticleFlowResult;
import com.cmsteamwork.cms.article.dto.ArticleListItemView;
import com.cmsteamwork.cms.article.dto.ArticleUpdateRequest;
import com.cmsteamwork.cms.article.dto.ArticleView;
import com.cmsteamwork.cms.article.dto.BatchDeleteRequest;
import com.cmsteamwork.cms.article.dto.RescheduleRequest;
import com.cmsteamwork.cms.article.flow.ArticleStateMachine;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.aop.OperationLog;
import com.cmsteamwork.cms.common.dto.BatchResult;
import com.cmsteamwork.cms.common.dto.PageResult;
import com.cmsteamwork.cms.security.RequiresPermission;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 文章接口 #6～#10、#11～#13、#42（<b>归属 C + G</b>；api-spec §6.1～§6.5.1、§5.1～§5.3）。
 *
 * <p>本类只做三件事：接收参数、调 Service / 状态机、包统一响应体。所有业务判定都在
 * Service、状态机与 SQL 里，权限判定只由 {@link RequiresPermission} 注解完成——
 * <b>这里不写任何 if (admin)</b>：权限闸拦管理员对内容接口的调用（返回 404），
 * 归属闸拦编辑访问他人文章（也返回 404）。
 *
 * <p>为什么每个方法都必须有 {@code @RequiresPermission}：启动时的
 * {@code PermissionCoverageChecker} 会扫描全部后台接口，漏一个应用就起不来（BR-RBAC-003）。
 *
 * <p><b>#11/#12/#13 说明</b>：编辑侧状态迁移（提交 / 撤回 / 改期）归属 G，
 * 业务逻辑在 {@link ArticleStateMachine}。Controller 只负责解析路径参数、
 * 调状态机、包响应，不判状态、不写留痕。
 */
@RestController
@RequestMapping("/api/articles")
public class ArticleController {

    private final ArticleService articleService;
    private final ArticleQueryService queryService;
    private final ArticleScopeResolver scopeResolver;
    private final ArticleStateMachine stateMachine;

    public ArticleController(ArticleService articleService,
                             ArticleQueryService queryService,
                             ArticleScopeResolver scopeResolver,
                             ArticleStateMachine stateMachine) {
        this.articleService = articleService;
        this.queryService = queryService;
        this.scopeResolver = scopeResolver;
        this.stateMachine = stateMachine;
    }

    /**
     * #6 文章列表。编辑只看到本人文章，管理员看到全部（作用域由 scope 决定，不靠前端传参）。
     *
     * <p>查询参数全部原样透传给 {@link ArticleFilter}：格式与白名单校验在那一处完成，
     * 控制器不重复解析，避免「列表能过、计数不能过」这类口径分裂。
     */
    @GetMapping
    @RequiresPermission("article:read")
    public ApiResponse<PageResult<ArticleListItemView>> list(
            @RequestParam(name = "status", required = false) List<String> status,
            @RequestParam(name = "category_id", required = false) Long categoryId,
            @RequestParam(name = "tag_ids", required = false) List<Long> tagIds,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "title", required = false) String title,
            @RequestParam(name = "author_id", required = false) Long authorId,
            @RequestParam(name = "created_from", required = false) String createdFrom,
            @RequestParam(name = "created_to", required = false) String createdTo,
            @RequestParam(name = "updated_from", required = false) String updatedFrom,
            @RequestParam(name = "updated_to", required = false) String updatedTo,
            @RequestParam(name = "published_from", required = false) String publishedFrom,
            @RequestParam(name = "published_to", required = false) String publishedTo,
            @RequestParam(name = "sort", required = false) List<String> sort,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "page_size", required = false) Integer pageSize) {

        // v2.6 把 title 定为 keyword 的旧别名（§16 冲突 8）：两者同时出现时以 keyword 为准
        String resolvedKeyword = keyword != null ? keyword : title;
        ArticleFilter filter = ArticleFilter.of(status, categoryId, tagIds, resolvedKeyword, authorId,
                createdFrom, createdTo, updatedFrom, updatedTo, publishedFrom, publishedTo,
                sort, page, pageSize);
        return ApiResponse.ok(queryService.list(filter, scopeResolver.current()));
    }

    /**
     * #8 文章详情。
     *
     * <p>管理员看「待审核」文章时会带回 {@code current_submission_id}，审核通过 / 驳回必须回传它，
     * 防止拿旧页面审核新内容（SRS §5.6、40901）。
     */
    @GetMapping("/{id}")
    @RequiresPermission("article:read")
    public ApiResponse<ArticleView> detail(@PathVariable("id") long id) {
        return ApiResponse.ok(queryService.detail(id, scopeResolver.current()));
    }

    /**
     * #7 创建草稿。状态固定 {@code DRAFT}、作者固定当前用户；媒体在创建后再上传并在这里关联。
     *
     * <p>成功返回 201，{@code data} 为完整 Article（含 {@code version=0}，
     * 前端编辑页保存时必须带它回来）。
     *
     * <p>操作日志：{@code ARTICLE} / {@code ARTICLE_CREATE}。创建成功的文章 id 由 SpEL 从返回值取
     * （{@code #result} 由切面在方法返回后注入）；创建失败时 target 为空，仍记一条失败记录。
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission("article:create")
    @OperationLog(module = "ARTICLE", operation = "ARTICLE_CREATE",
            targetType = "ARTICLE", targetId = "#result?.data()?.id()")
    public ApiResponse<ArticleView> create(@RequestBody(required = false) ArticleCreateRequest request) {
        if (request == null) {
            // 请求体是字面量 null 时 Jackson 给 null，不判空会 NPE → 500
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return ApiResponse.ok(articleService.create(request));
    }

    /**
     * #9 编辑（全量替换）。{@code expected_version} 是编辑页加载时拿到的版本号：
     * 两个标签页同时编辑，后保存的一方得到 40907，不会被静默覆盖。
     *
     * <p>操作日志：{@code ARTICLE} / {@code ARTICLE_UPDATE}，目标是被编辑的文章 id。
     */
    @PutMapping("/{id}")
    @RequiresPermission("article:update")
    @OperationLog(module = "ARTICLE", operation = "ARTICLE_UPDATE",
            targetType = "ARTICLE", targetId = "#id")
    public ApiResponse<ArticleView> update(@PathVariable("id") long id,
                                           @RequestBody(required = false) ArticleUpdateRequest request) {
        if (request == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return ApiResponse.ok(articleService.update(id, request));
    }

    /**
     * #10 删除草稿（逻辑删除，不可恢复）。{@code confirm=true} 是二次确认标记，
     * 缺失返回 40013；只有「从未提交过」的草稿可删（40903）。
     *
     * <p>操作日志：{@code ARTICLE} / {@code ARTICLE_DELETE}，目标是被逻辑删除的文章 id。
     */
    @DeleteMapping("/{id}")
    @RequiresPermission("article:delete")
    @OperationLog(module = "ARTICLE", operation = "ARTICLE_DELETE",
            targetType = "ARTICLE", targetId = "#id")
    public ApiResponse<Void> delete(@PathVariable("id") long id,
                                    @RequestParam(name = "confirm", required = false) Boolean confirm) {
        articleService.delete(id, confirm);
        return ApiResponse.ok();
    }

    /**
     * #42 批量删除草稿：逐条独立事务，失败条目在 {@code data.results} 里逐条给码。
     *
     * <p>放在 {@code /batch-delete} 而不是复用 #10：批量语义（部分成功、逐条结果）
     * 与单条完全不同，合成一个接口会让「失败时到底删了几条」变得不可解释。
     *
     * <p>操作日志：{@code ARTICLE} / {@code ARTICLE_BATCH_DELETE}。批量不填 {@code targetId}
     * （architecture §5.7、schema §6.3：批量操作的 {@code target_id} 为空）；逐条结果在响应里。
     */
    @PostMapping("/batch-delete")
    @RequiresPermission("article:delete")
    @OperationLog(module = "ARTICLE", operation = "ARTICLE_BATCH_DELETE", targetType = "ARTICLE")
    public ApiResponse<BatchResult> batchDelete(@RequestBody(required = false) BatchDeleteRequest request) {
        if (request == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return ApiResponse.ok(articleService.batchDelete(request));
    }

    // ========================================================================
    //  #11～#13 编辑侧状态迁移（归属 G）
    // ========================================================================

    /**
     * #11 提交审核（api-spec §5.1）。
     *
     * <p>状态机校验起点必须是 DRAFT / REJECTED / UNPUBLISHED，正文必须有标题、内容与分类。
     * 迁移为 PENDING_REVIEW，同时写一条 SUBMIT 留痕。
     */
    @PostMapping("/{id}/submit")
    @RequiresPermission("article:submit")
    @OperationLog(module = "ARTICLE", operation = "ARTICLE_SUBMIT",
            targetType = "ARTICLE", targetId = "#id")
    public ApiResponse<ArticleFlowResult> submit(@PathVariable("id") long id) {
        long actorId = CurrentUserHolder.require().userId();
        return ApiResponse.ok(stateMachine.submit(id, actorId));
    }

    /**
     * #12 撤回待发布文章（api-spec §5.2）。
     *
     * <p>只有 SCHEDULED 状态能撤回，且预定发布时间必须尚未到达。撤回后回到 DRAFT、
     * 预定时间置空，同时写一条 WITHDRAW 留痕。
     */
    @PostMapping("/{id}/withdraw")
    @RequiresPermission("article:withdraw")
    @OperationLog(module = "ARTICLE", operation = "ARTICLE_WITHDRAW",
            targetType = "ARTICLE", targetId = "#id")
    public ApiResponse<ArticleFlowResult> withdraw(@PathVariable("id") long id) {
        long actorId = CurrentUserHolder.require().userId();
        return ApiResponse.ok(stateMachine.withdraw(id, actorId));
    }

    /**
     * #13 改期（api-spec §5.3）。
     *
     * <p>只有 SCHEDULED 状态能改期，新的预定发布时间必须晚于当前时刻。
     * 状态保持 SCHEDULED，只更新 {@code scheduled_publish_time} 列，
     * 留痕记录变更前后两个时间。
     */
    @PostMapping("/{id}/reschedule")
    @RequiresPermission("article:reschedule")
    @OperationLog(module = "ARTICLE", operation = "ARTICLE_RESCHEDULE",
            targetType = "ARTICLE", targetId = "#id")
    public ApiResponse<ArticleFlowResult> reschedule(@PathVariable("id") long id,
                                                     @Valid @RequestBody RescheduleRequest request) {
        long actorId = CurrentUserHolder.require().userId();
        return ApiResponse.ok(stateMachine.reschedule(id, actorId, request.scheduledPublishTime()));
    }
}
