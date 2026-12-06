// 契约 mock：按 api-spec §1.4 / §1.5 / §3.2 / §10.2 / §11 实现三个公开出口。
// 只覆盖博客前台用到的 GET /api/public/articles（含 with_facets、q）、GET /api/public/articles/{id}、GET /api/media/{id}；
// 其他 /api/** 一律返回统一 404 体（本 mock 不模拟后台接口；分类 / 标签导航走 facets，没有单独的公开接口）。
import { articles, categories, tags, media } from './db.js'
import { makeCoverPng, makeDiagramPng, makeWav } from './assets.js'

/** api-spec §3.2：所有 404 逐字节一致 */
export const NOT_FOUND_BODY = JSON.stringify({ code: 40400, message: '资源不存在', data: null })

const ok = (data) => ({ status: 200, headers: { 'Content-Type': 'application/json; charset=utf-8' }, body: JSON.stringify({ code: 0, message: 'OK', data }) })
const notFound = () => ({ status: 404, headers: { 'Content-Type': 'application/json; charset=utf-8' }, body: NOT_FOUND_BODY })
const badRequest = (field, reason) => ({
  status: 400,
  headers: { 'Content-Type': 'application/json; charset=utf-8' },
  body: JSON.stringify({ code: 40000, message: '参数校验失败', data: { field_errors: [{ field, reason }] } }),
})

const ID_RE = /^[1-9]\d{0,18}$/
const catById = new Map(categories.map((c) => [c.id, c]))
const tagById = new Map(tags.map((t) => [t.id, t]))
const mediaUrl = (id) => (id == null ? null : `/api/media/${id}`)

/** §4.14 白名单投影：内部字段（状态、作者、轮次、驳回/下架原因、预定时间…）一律不出 */
export function toListItem(a) {
  return {
    id: a.id,
    title: a.title,
    excerpt: a.excerpt ?? '',
    cover_url: mediaUrl(a.cover_media_id),
    category: { id: a.category_id, name: catById.get(a.category_id).name },
    tags: a.tag_ids.map((id) => ({ id, name: tagById.get(id).name })),
    published_at: a.published_at,
  }
}

export function toDetail(a) {
  return { ...toListItem(a), content: a.content, audio_url: mediaUrl(a.audio_media_id) }
}

const published = () =>
  articles
    .filter((a) => a.status === 'PUBLISHED')
    .sort((x, y) => Date.parse(y.published_at) - Date.parse(x.published_at) || y.id - x.id)

function intParam(sp, name, { def, min, max }) {
  const raw = sp.get(name)
  if (raw === null || raw === '') return { value: def }
  if (!/^\d+$/.test(raw)) return { error: badRequest(name, '必须是整数') }
  const n = Number(raw)
  if (n < min || (max && n > max)) return { error: badRequest(name, max ? `取值范围 ${min}～${max}` : `不能小于 ${min}`) }
  return { value: n }
}

const Q_MAX = 100

/** api-spec §11.1：把关键字转成 LIKE 模式 '%…%'，先转义 \ % _（ESCAPE '\'） */
export const toLikePattern = (q) => `%${q.replace(/[\\%_]/g, (c) => `\\${c}`)}%`

/** 按 SQL LIKE 语义匹配（% 任意串、_ 任意单字符、\ 转义下一个字符），大小写不敏感，模拟 MySQL 默认排序规则 */
export function likeMatch(pattern, text) {
  let re = ''
  for (let i = 0; i < pattern.length; i++) {
    const c = pattern[i]
    if (c === '\\' && i + 1 < pattern.length) re += escapeRe(pattern[++i])
    else if (c === '%') re += '[\\s\\S]*'
    else if (c === '_') re += '[\\s\\S]'
    else re += escapeRe(c)
  }
  return new RegExp(`^${re}$`, 'iu').test(text)
}
const escapeRe = (c) => c.replace(/[.*+?^${}()|[\]\\/]/g, '\\$&')

/**
 * §4.14 PublicFacets：全部已发布文章当前引用的分类、标签，与本次筛选、分页无关。
 * 分类为树形（§4.7.1 CategoryNode，只含 id/name/children）：只出现启用分类，
 * 父分类停用时整枝不出现（BR-TAX-008）；一级按 sort_order、id 升序，children 同样排序。
 *
 * 一级分类的两种出现方式（api-spec §16-#18 暂定口径，与后端 `PublicCategoryTree` 一致）：
 *   ① 自身被已发布文章引用；
 *   ② 自身未被引用、但下面有被引用的子分类——否则文章卡片上的分类链接落到
 *      /category/:id 时，父级不在导航里、也无处可回。这类节点点进去是空列表，属已知代价。
 */
export function publicFacets() {
  const rows = published()
  const used = new Set(rows.map((a) => a.category_id))
  const enabled = (c) => c && c.status === 'ENABLED'
  const byParent = (parentId) =>
    categories
      .filter((c) => c.parent_id === parentId && enabled(c) && used.has(c.id))
      .sort((x, y) => x.sort_order - y.sort_order || x.id - y.id)
      .map((c) => ({
        id: c.id,
        name: c.name,
        // 最多两级（BR-TAX-006），子分类的 children 恒为 []
        children: c.parent_id === null ? byParent(c.id) : [],
      }))
  const roots = categories
    .filter((c) => c.parent_id === null && enabled(c))
    .sort((x, y) => x.sort_order - y.sort_order || x.id - y.id)
    .map((c) => ({ id: c.id, name: c.name, children: byParent(c.id) }))
    .filter((c) => used.has(c.id) || c.children.length > 0)
  const tagIds = [...new Set(rows.flatMap((a) => a.tag_ids))].sort((x, y) => x - y)
  return {
    categories: roots,
    tags: tagIds.map((id) => ({ id, name: tagById.get(id).name })),
  }
}

/** GET /api/public/articles：只给已发布；未知参数（status、author_id…）忽略；tag_ids 交集 */
export function listPublished(sp) {
  const page = intParam(sp, 'page', { def: 1, min: 1 })
  if (page.error) return page.error
  const size = intParam(sp, 'page_size', { def: 20, min: 1, max: 100 })
  if (size.error) return size.error
  const cat = sp.get('category_id')
  if (cat !== null && cat !== '' && !ID_RE.test(cat)) return badRequest('category_id', '必须是正整数')
  const tagIds = sp.getAll('tag_ids').filter((v) => v !== '')
  if (tagIds.some((v) => !ID_RE.test(v))) return badRequest('tag_ids', '必须是正整数')
  const q = (sp.get('q') ?? '').trim()
  if ([...q].length > Q_MAX) return badRequest('q', `不能超过 ${Q_MAX} 个字符`)
  const wf = sp.get('with_facets')
  if (wf !== null && wf !== 'true' && wf !== 'false') return badRequest('with_facets', '只接受 true / false')
  const sorts = sp.getAll('sort').filter((s) => s !== '')
  let sortDir = null
  for (const item of sorts) {
    const [field, dir] = item.split(',')
    if (field !== 'published_at' || (dir !== 'asc' && dir !== 'desc')) {
      return { status: 400, headers: { 'Content-Type': 'application/json; charset=utf-8' }, body: JSON.stringify({ code: 40018, message: '排序字段不合法', data: null }) }
    }
    sortDir = dir
  }

  let rows = published()
  if (sortDir === 'asc') rows = rows.slice().sort((x, y) => Date.parse(x.published_at) - Date.parse(y.published_at) || x.id - y.id)
  if (cat) {
    // 一级分类筛选含其子分类（BR-SEARCH-008、api-spec §11.1）；两级结构，直接取直接子级
    const id = Number(cat)
    const ids = new Set([id, ...categories.filter((c) => c.parent_id === id).map((c) => c.id)])
    rows = rows.filter((a) => ids.has(a.category_id))
  }
  for (const t of new Set(tagIds.map(Number))) rows = rows.filter((a) => a.tag_ids.includes(t))
  if (q) {
    // 只匹配标题或摘要，不匹配正文（SRS §3.2 不做全文检索）
    const pat = toLikePattern(q)
    rows = rows.filter((a) => likeMatch(pat, a.title) || likeMatch(pat, a.excerpt ?? ''))
  }
  const start = (page.value - 1) * size.value
  return ok({
    items: rows.slice(start, start + size.value).map(toListItem),
    page: page.value,
    page_size: size.value,
    total: rows.length, // total 基于筛选后的结果集（X-ISO-03）
    facets: wf === 'true' ? publicFacets() : null,
  })
}

/** GET /api/public/articles/{id}：不存在与非已发布返回完全相同的 404 */
export function getPublished(id) {
  if (!ID_RE.test(id)) return notFound()
  const a = articles.find((x) => x.id === Number(id))
  if (!a || a.status !== 'PUBLISHED') return notFound()
  return ok(toDetail(a))
}

const isReferenced = (m, a) =>
  !m.unreferenced &&
  (a.cover_media_id === m.id || a.audio_media_id === m.id || a.content.includes(`/api/media/${m.id}`))

const byteCache = new Map()
function mediaBytes(m) {
  if (!byteCache.has(m.id)) {
    if (m.kind === 'cover') byteCache.set(m.id, { type: 'image/png', buf: makeCoverPng(m.id, ...m.palette) })
    else if (m.kind === 'diagram') byteCache.set(m.id, { type: 'image/png', buf: makeDiagramPng() })
    else byteCache.set(m.id, { type: 'audio/wav', buf: makeWav() })
  }
  return byteCache.get(m.id)
}

/** GET /api/media/{id}：匿名只有「已发布文章当前引用的媒体」可读，其余一律 404（§10.2） */
export function getMedia(id, range) {
  if (!ID_RE.test(id)) return notFound()
  const m = media.find((x) => x.id === Number(id))
  const a = m && articles.find((x) => x.id === m.article_id)
  if (!m || !a || a.status !== 'PUBLISHED' || !isReferenced(m, a)) return notFound()
  const { type, buf } = mediaBytes(m)
  const headers = {
    'Content-Type': type,
    'Cache-Control': 'no-store', // 不加缓存，下架后立即失效（architecture §4.3）
    'X-Content-Type-Options': 'nosniff',
    'Accept-Ranges': 'bytes',
  }
  const r = range && /^bytes=(\d*)-(\d*)$/.exec(range)
  if (r && (r[1] || r[2])) {
    let start = r[1] ? Number(r[1]) : buf.length - Number(r[2])
    let end = r[1] && r[2] ? Number(r[2]) : buf.length - 1
    start = Math.max(0, start)
    end = Math.min(end, buf.length - 1)
    if (start <= end) {
      return { status: 206, headers: { ...headers, 'Content-Range': `bytes ${start}-${end}/${buf.length}` }, body: buf.subarray(start, end + 1) }
    }
  }
  return { status: 200, headers, body: buf }
}

/** 路由入口：返回 {status, headers, body}，便于单测 */
export function handle(method, rawUrl, headers = {}) {
  const url = new URL(rawUrl, 'http://mock.local')
  const path = url.pathname.replace(/\/+$/, '')
  if (method !== 'GET' && method !== 'HEAD') return notFound()
  if (path === '/api/public/articles') return listPublished(url.searchParams)
  let m = /^\/api\/public\/articles\/([^/]+)$/.exec(path)
  if (m) return getPublished(decodeURIComponent(m[1]))
  m = /^\/api\/media\/([^/]+)\/download$/.exec(path)
  if (m) {
    const file = getMedia(decodeURIComponent(m[1]), headers.range)
    if (file.status !== 200 && file.status !== 206) return file
    const name = `media-${m[1]}`
    return {
      ...file,
      headers: {
        ...file.headers,
        'Content-Disposition': `attachment; filename="${name}"`,
      },
    }
  }
  m = /^\/api\/media\/([^/]+)$/.exec(path)
  if (m) return getMedia(decodeURIComponent(m[1]), headers.range)
  return notFound()
}
