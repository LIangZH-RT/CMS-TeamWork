// 前端 API 模块 → openapi.yaml 路径对账（去 mock 联调的唯一自动化手段）。
//
// 为什么需要它：前端自合入起只对过 mock/handlers.js，而 mock 是照着契约手写的第二份实现。
// 契约一旦改路径（例如 v0.3 把 facets.categories 改成树形、或 5.4 把 #6 的 title 改 keyword），
// mock 与真实后端会同时「看起来没事」，直到打开页面才发现 404。这条测试把
// 「前端会请求哪些路径」与「契约声明了哪些路径」在 vitest 里对账。
//
// 范围与已知局限（与 MvcRouteScanner 一致）：只比对「方法 + 路径模板」是否存在，
// 不比对查询参数、请求体字段与响应字段。后者需要真实后端或 JSON Schema 校验，留到 M5。
import { readFileSync, readdirSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

// vitest 以 web/ 为根启动（见 vite.config.js 的 test 配置），故用 cwd 拼路径；
// jsdom 下 import.meta.url 不是 file: 方案，fileURLToPath 会抛错。
const WEB_ROOT = process.cwd()
const API_DIR = resolve(WEB_ROOT, 'src/api')
const OPENAPI = resolve(WEB_ROOT, '../doc/api/openapi.yaml')

/** 从 openapi.yaml 的 paths 段取「METHOD 路径模板」，只做缩进扫描，不引入 YAML 依赖。 */
function readContractRoutes() {
  const text = readFileSync(OPENAPI, 'utf8')
  const routes = new Set()
  let currentPath = null
  for (const line of text.split(/\r?\n/)) {
    const pathMatch = /^ {2}(\/\S+):\s*$/.exec(line)
    if (pathMatch) {
      currentPath = pathMatch[1]
      continue
    }
    if (/^ {0,2}\S/.test(line)) currentPath = null // 离开 paths 段
    const methodMatch = /^ {4}(get|post|put|patch|delete):\s*$/.exec(line)
    if (currentPath && methodMatch) {
      routes.add(`${methodMatch[1].toUpperCase()} ${currentPath}`)
    }
  }
  return routes
}

/** 前端真实会请求的「METHOD 路径模板」；${...} 归一成 {x} 后与契约比较。 */
function readFrontendRoutes() {
  const routes = new Set()
  for (const file of readdirSync(API_DIR).filter((f) => f.endsWith('.js') && !f.endsWith('.test.js'))) {
    const text = readFileSync(`${API_DIR}/${file}`, 'utf8')
    const call = /http\.(get|post|put|patch|delete)\(\s*[`'"]([^`'"]+)/g
    let match
    while ((match = call.exec(text))) {
      const template = match[2]
        .replace(/\$\{[^}]+\}/g, '{x}')
        .replace(/\/api\/articles\/\{x\}(?=\/|$)/g, '/api/articles/{id}')
        .replace(/\/api\/media\/\{x\}(?=\/|$)/g, '/api/media/{media_id}')
        .replace(/\/api\/public\/articles\/\{x\}(?=\/|$)/g, '/api/public/articles/{id}')
        .replace(/\/api\/admin\/users\/\{x\}/g, '/api/admin/users/{id}')
        .replace(/\/api\/categories\/\{x\}/g, '/api/categories/{id}')
        .replace(/\/api\/tags\/\{x\}/g, '/api/tags/{id}')
      routes.add(`${match[1].toUpperCase()} ${template}`)
    }
  }
  return routes
}

describe('前端请求路径与 openapi.yaml 对账', () => {
  it('契约 paths 能解析出路由（解析器自身有效）', () => {
    expect(readContractRoutes().size).toBeGreaterThan(20)
  })

  it('前端 API 模块的每个请求路径都在契约里声明', () => {
    const contract = readContractRoutes()
    const missing = [...readFrontendRoutes()].filter((r) => !contract.has(r)).sort()
    expect(missing).toEqual([])
  })
})
