import { Hono } from 'hono'
import { getCookie, setCookie } from 'hono/cookie'
import { SignJWT, jwtVerify } from 'jose'
import { verifyApp, type AppConfig } from './app-check.ts'

type Env = AppConfig & { SESSION_KEY: string; ASSETS: { fetch(request: Request): Promise<Response> } }
const cookie = '__Host-viewer'
const audience = 'avatar-v1'

export function createViewer(verify: (token: string, env: AppConfig) => Promise<number> = verifyApp) {
  const app = new Hono<{ Bindings: Env }>()
  app.use('*', async (c, next) => {
    c.header('Cache-Control', 'private, no-store')
    if (new URL(c.req.url).protocol !== 'https:' || !c.env.SESSION_KEY) return c.body(null, 403)
    await next()
  })
  app.post('/session', async c => {
    const proof = c.req.header('X-Firebase-AppCheck')
    if (!proof) return c.body(null, 401)
    const expires = await verify(proof, c.env).catch(() => 0)
    const now = Math.floor(Date.now() / 1000)
    const ttl = Math.min(900, expires - now)
    if (ttl <= 0) return c.body(null, 401)
    const session = await new SignJWT({}).setProtectedHeader({ alg: 'HS256' })
      .setIssuedAt(now).setAudience(audience).setExpirationTime(now + ttl)
      .sign(new TextEncoder().encode(c.env.SESSION_KEY))
    setCookie(c, cookie, session, { secure: true, httpOnly: true, sameSite: 'Strict', path: '/', maxAge: ttl })
    return c.body(null, 204)
  })
  app.get('/', async c => {
    const token = getCookie(c, cookie)
    if (!token || !await jwtVerify(token, new TextEncoder().encode(c.env.SESSION_KEY), {
      algorithms: ['HS256'], audience, requiredClaims: ['exp', 'iat'], maxTokenAge: 900,
    }).catch(() => null)) return c.body(null, 401)
    const asset = await c.env.ASSETS.fetch(new Request(new URL('/index.html', c.req.url)))
    if (asset.status !== 200 || !asset.body) return c.body(null, 503)
    c.header('Content-Type', 'text/html; charset=utf-8')
    c.header('Content-Security-Policy', "frame-ancestors 'none'; base-uri 'none'; form-action 'none'")
    c.header('X-Content-Type-Options', 'nosniff')
    c.header('Referrer-Policy', 'no-referrer')
    return c.body(asset.body)
  })
  return app
}
export default createViewer()
