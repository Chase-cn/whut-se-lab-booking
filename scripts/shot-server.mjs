// 截图辅助服务：静态托管 frontend/dist，并在 index.html 中注入 localStorage 引导脚本。
// 仅用于本机生成运行截图（docs/screenshots），不参与生产部署。
// 用法：node scripts/shot-server.mjs [port] [distDir]
// URL 约定：http://127.0.0.1:4180/?token=<jwt>&user=<json>#/route
import {createServer, request} from 'node:http'
import {readFile} from 'node:fs/promises'
import {existsSync} from 'node:fs'
import path from 'node:path'
import {fileURLToPath} from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const port = Number(process.argv[2] || 4180)
const root = path.resolve(process.argv[3] || path.join(here, '..', 'frontend', 'dist'))

const TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.woff2': 'font/woff2',
  '.woff': 'font/woff',
  '.ttf': 'font/ttf'
}

function bootstrapScript(token, user) {
  const t = JSON.stringify(token || '')
  const u = JSON.stringify(user || '')
  return `<script>
(function(){
  var token = ${t}, user = ${u};
  try {
    if (token) { localStorage.setItem('lab_token', token); localStorage.setItem('lab_user', user); }
    else { localStorage.removeItem('lab_token'); localStorage.removeItem('lab_user'); }
  } catch (e) {}
})();
</script>`
}

const server = createServer(async (req, res) => {
  try {
    const url = new URL(req.url, 'http://127.0.0.1')
    let pathname = decodeURIComponent(url.pathname)

    // 前端以相对路径 /api 发请求，静态服务要把 /api 反代到后端，截图才能拿到真实数据
    if (pathname.startsWith('/api/')) {
      const upstream = request(
        {host: '127.0.0.1', port: 8080, path: req.url, method: req.method, headers: {...req.headers, host: '127.0.0.1:8080'}},
        up => {
          res.writeHead(up.statusCode || 502, up.headers)
          up.pipe(res)
        })
      upstream.on('error', e => res.writeHead(502).end(String(e)))
      req.pipe(upstream)
      return
    }

    if (pathname === '/' || pathname === '/index.html') {
      let html = await readFile(path.join(root, 'index.html'), 'utf8')
      const token = url.searchParams.get('token') || ''
      const user = url.searchParams.get('user') || ''
      html = html.replace('<head>', '<head>' + bootstrapScript(token, user))
      res.writeHead(200, {'Content-Type': TYPES['.html']})
      return res.end(html)
    }
    const file = path.join(root, pathname)
    if (!file.startsWith(root) || !existsSync(file)) {
      res.writeHead(404).end('not found')
      return
    }
    const ext = path.extname(file).toLowerCase()
    const body = await readFile(file)
    res.writeHead(200, {'Content-Type': TYPES[ext] || 'application/octet-stream'})
    res.end(body)
  } catch (e) {
    res.writeHead(500).end(String(e))
  }
})

server.listen(port, '127.0.0.1', () => {
  console.log(`shot-server http://127.0.0.1:${port} -> ${root}`)
})
