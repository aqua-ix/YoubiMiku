import { createRemoteJWKSet, jwtVerify } from 'jose'

const authKeys = createRemoteJWKSet(new URL(
  'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com'
))
const appKeys = createRemoteJWKSet(new URL('https://firebaseappcheck.googleapis.com/v1/jwks'))

export async function identity(request, env, keys = [authKeys, appKeys]) {
  const bearer = request.headers.get('Authorization')?.match(/^Bearer (\S+)$/)
  const app = request.headers.get('X-Firebase-AppCheck')
  const { PROJECT_ID: id, PROJECT_NUMBER: number, APP_ID: appId } = env
  if (!bearer || !app || !id || !number || !appId) throw Error('Missing credentials')
  const options = { algorithms: ['RS256'], requiredClaims: ['sub', 'exp', 'iat'], typ: 'JWT' }
  const [user, check] = await Promise.all([
    jwtVerify(bearer[1], keys[0], {
      ...options, issuer: 'https://securetoken.google.com/' + id, audience: id,
      requiredClaims: [...options.requiredClaims, 'auth_time']
    }),
    jwtVerify(app, keys[1], {
      ...options, issuer: 'https://firebaseappcheck.googleapis.com/' + number,
      audience: 'projects/' + number, subject: appId
    })
  ])
  const { sub, iat, auth_time } = user.payload
  const now = Date.now() / 1000
  if (typeof sub !== 'string' || !sub || sub.length > 128 || iat > now ||
      typeof auth_time !== 'number' || auth_time > now || check.payload.iat > now) {
    throw Error('Invalid claims')
  }
  return sub
}

function fail(status) {
  const headers = new Headers({ 'Cache-Control': 'no-store' })
  if (status === 429) headers.set('Retry-After', '60')
  return new Response(null, { status, headers })
}

// Only explicitly public, immutable media can be reused in the app's memory.
// Never allow a shared HTTP cache to serve an authenticated response.
function reusableAsset(url, response) {
  if (url.search || response.headers.has('Set-Cookie') || response.headers.has('Vary')) return false
  const type = response.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase()
  if (!['image/png', 'image/webp', 'image/jpeg', 'font/woff2'].includes(type)) return false
  const policy = response.headers.get('Cache-Control')?.toLowerCase().split(',').map(s => s.trim()) ?? []
  if (policy.some(value => /^(no-store|private|no-cache)\b/.test(value))) return false
  const lifetime = policy.find(value => /^max-age=\d+$/.test(value))
  const remaining = Number(lifetime?.slice(8)) - Number(response.headers.get('Age'))
  return policy.includes('public') && policy.includes('immutable') && remaining >= 300
}

async function chat(request, env, send) {
  if (!/^application\/json(?:;|$)/i.test(request.headers.get('Content-Type') || '')) return fail(415)
  const size = Number(request.headers.get('Content-Length'))
  if (!Number.isSafeInteger(size) || size < 1) return fail(411)
  if (size > 32768) return fail(413)
  const data = await request.json().catch(() => null)
  const messages = data?.messages
  if (!Array.isArray(messages) || messages.length < 2 || messages.length > 32 ||
      messages[0]?.role !== 'system' || messages.at(-1)?.role !== 'user' ||
      messages.some((m, i) => typeof m?.content !== 'string' || !m.content.trim() ||
        m.content.length > 8192 || (i && !['user', 'assistant'].includes(m.role)))) return fail(400)
  const limit = data.max_tokens ?? 512
  if (!Number.isSafeInteger(limit) || limit <= 0) return fail(400)
  if (!env.AIG_TOKEN || !env.ACCOUNT_ID || !env.GATEWAY_ID) return fail(503)
  const url = 'https://gateway.ai.cloudflare.com/v1/' +
    env.ACCOUNT_ID + '/' + env.GATEWAY_ID + '/openai/chat/completions'
  const response = await send(url, {
    method: 'POST', redirect: 'manual',
    headers: {
      'Content-Type': 'application/json',
      'cf-aig-authorization': 'Bearer ' + env.AIG_TOKEN,
      'cf-aig-collect-log': 'false',
      'cf-aig-skip-cache': 'true'
    },
    body: JSON.stringify({
      model: env.MODEL || 'gpt-4o-mini', stream: true, store: false,
      max_completion_tokens: Math.min(limit, 512),
      messages: messages.map(({ role, content }) => ({ role, content }))
    })
  })
  if (response.status === 429) return fail(429)
  if (response.status !== 200 || !response.headers.get('content-type')?.startsWith('text/event-stream')) {
    return fail(502)
  }
  return new Response(response.body, {
    headers: { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-store' }
  })
}

async function avatar(url, env, send) {
  if (!env.AVATAR_ORIGIN || !env.ACCESS_ID || !env.ACCESS_SECRET) return fail(503)
  const target = new URL(env.AVATAR_ORIGIN)
  if (target.protocol !== 'https:' || target.origin === url.origin) return fail(503)
  // Assign the path separately so a leading double slash cannot change the origin.
  target.pathname = url.pathname
  target.search = url.search
  const response = await send(target, {
    redirect: 'manual',
    headers: { 'CF-Access-Client-Id': env.ACCESS_ID, 'CF-Access-Client-Secret': env.ACCESS_SECRET }
  })
  if (response.status === 429) return fail(429)
  if (response.status !== 200) return fail(response.status === 404 ? 404 : 502)
  const headers = new Headers({ 'Cache-Control': 'no-store' })
  if (reusableAsset(url, response)) headers.set('X-Avatar-Memory-Cache', '300')
  for (const name of ['Content-Type', 'Content-Security-Policy', 'X-Content-Type-Options']) {
    if (response.headers.has(name)) headers.set(name, response.headers.get(name))
  }
  return new Response(response.body, { headers })
}

export async function handle(request, env, verify = identity, send = fetch) {
  const url = new URL(request.url)
  if (url.protocol !== 'https:') return fail(400)
  const isChat = url.pathname === '/v1/chat'
  if (request.method !== (isChat ? 'POST' : 'GET')) return fail(405)
  if (isChat && env.CHAT_ENABLED !== 'true') return fail(503)
  let uid
  try {
    uid = await verify(request, env)
  } catch {
    return fail(401)
  }
  try {
    const limiter = isChat ? env.CHAT_LIMIT : env.ASSET_LIMIT
    if (!(await limiter.limit({ key: uid })).success) return fail(429)
    return await (isChat ? chat(request, env, send) : avatar(url, env, send))
  } catch {
    return fail(502)
  }
}

export default { fetch: (request, env) => handle(request, env) }
