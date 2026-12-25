import { test } from 'node:test'
import assert from 'node:assert/strict'
import { generateKeyPair, SignJWT } from 'jose'
import { handle, identity } from './index.js'

const allow = { limit: async () => ({ success: true }) }
const env = {
  CHAT_ENABLED: 'true',
  PROJECT_ID: 'demo', PROJECT_NUMBER: '42', APP_ID: 'android',
  ACCOUNT_ID: 'account', GATEWAY_ID: 'gateway', AIG_TOKEN: 'mock',
  AVATAR_ORIGIN: 'https://avatar.example', ACCESS_SECRET: 'mock', ACCESS_ID: 'mock',
  CHAT_LIMIT: allow, ASSET_LIMIT: allow
}
const messages = [{ role: 'system', content: 'hello' }, { role: 'user', content: 'こんにちは' }]
const mockUser = async () => 'user'
function post(data = { messages }) {
  const body = JSON.stringify(data)
  return new Request('https://worker.example/v1/chat', {
    method: 'POST', body,
    headers: { 'Content-Length': String(Buffer.byteLength(body)), 'Content-Type': 'application/json' }
  })
}

test('requires both Firebase credentials and binds the app and project', async () => {
  const request = post()
  assert.equal((await handle(request, env)).status, 401)
  const pair = await generateKeyPair('RS256')
  const keys = [pair.publicKey, pair.publicKey]
  const sign = (issuer, audience, sub) => new SignJWT({ auth_time: Math.floor(Date.now()/1000) })
    .setProtectedHeader({ alg: 'RS256', typ: 'JWT' }).setIssuedAt().setExpirationTime('1m')
    .setSubject(sub).setIssuer(issuer).setAudience(audience).sign(pair.privateKey)
  request.headers.set('Authorization', 'Bearer ' + await sign('https://securetoken.google.com/demo', 'demo', 'u'))
  await assert.rejects(identity(request, env, keys))
  request.headers.set('X-Firebase-AppCheck', await sign(
    'https://firebaseappcheck.googleapis.com/42', ['projects/42'], 'android'))
  assert.equal(await identity(request, env, keys), 'u')
  await assert.rejects(identity(request, { ...env, APP_ID: 'other' }, keys))
  await assert.rejects(identity(request, { ...env, PROJECT_ID: 'other' }, keys))
})

test('limits input and requests before inference', async () => {
  for (const [data, status] of [[{},400], [{messages:messages.slice(1)},400],
    [{messages,max_tokens:-1},400], [{messages,pad:'x'.repeat(32768)},413]]) {
    assert.equal((await handle(post(data), env, mockUser, null)).status, status)
  }
  const denied = { limit: async () => ({ success: false }) }
  assert.equal((await handle(post(), { ...env, CHAT_LIMIT: denied }, mockUser, null)).status, 429)
})

test('streams BYOK responses and strips untrusted options and headers', async () => {
  const request = post({ messages, model: 'other', max_tokens: 99999, tools: [{}] })
  request.headers.set('Authorization', 'Bearer local')
  const result = await handle(request, env, mockUser, async (url, init) => {
    assert.equal(url, 'https://gateway.ai.cloudflare.com/v1/account/gateway/openai/chat/completions')
    assert.equal(init.headers['cf-aig-authorization'], 'Bearer mock')
    assert.equal(init.headers['cf-aig-collect-log'], 'false')
    assert.equal(new Headers(init.headers).has('Authorization'), false)
    assert.deepEqual(JSON.parse(init.body), {
      model: 'gpt-4o-mini', max_completion_tokens: 512, stream: true, messages, store: false
    })
    return new Response('data: [DONE]\n\n', { headers: { 'Content-Type': 'text/event-stream' } })
  })
  assert.equal(await result.text(), 'data: [DONE]\n\n')
})

test('isolates avatar host, cookies and redirects', async () => {
  const req = new Request('https://worker.example//other.example/a')
  const result = await handle(req, env, mockUser, async (url, init) => {
    assert.equal(url.origin, env.AVATAR_ORIGIN)
    assert.equal(init.redirect, 'manual')
    assert.equal(init.headers['CF-Access-Client-Secret'], 'mock')
    return new Response('ok', { headers: { 'Set-Cookie': 'private' } })
  })
  assert.equal(await result.text(), 'ok')
  assert.equal(result.headers.has('Set-Cookie'), false)
  assert.equal((await handle(req, env, mockUser, async () => Response.redirect('https://other.example'))).status, 502)
})

test('chat is off until enabled, even with valid credentials', async () => {
  for (const value of [undefined, 'false', '1']) {
    const result = await handle(post(), { ...env, CHAT_ENABLED: value }, mockUser, null)
    assert.equal(result.status, 503)
  }
})

test('quota responses tell the client to pause without retrying paid calls', async () => {
  const blocked = { limit: async () => ({ success: false }) }
  for (const req of [post(), new Request('https://worker.example/a.png')]) {
    let calls = 0
    const send = async () => { calls++; return new Response(null, { status: 429 }) }
    const denied = await handle(req, { ...env, CHAT_LIMIT: blocked, ASSET_LIMIT: blocked }, mockUser, send)
    assert.equal(denied.status, 429)
    assert.equal(denied.headers.get('Retry-After'), '60')
    assert.equal(calls, 0)
    const upstream = await handle(req, env, mockUser, send)
    assert.equal(upstream.status, 429)
    assert.equal(upstream.headers.get('Retry-After'), '60')
    assert.equal(calls, 1)
  }
})

test('only long-lived public immutable avatar assets get a memory hint', async () => {
  const policy = 'public, immutable, max-age=600'
  for (const [extra, query, allowed] of [
    [{}, '', true], [{ Age: '301' }], [{ 'Content-Type': 'text/html' }],
    [{ 'Set-Cookie': 'a=b' }], [{ Vary: 'Cookie' }], [{}, '?token=example'],
    [{ 'Cache-Control': 'private, immutable, max-age=600' }],
    [{ 'Cache-Control': policy + ', no-store' }], [{ 'Cache-Control': 'public, max-age=600' }]
  ]) {
    const req = new Request('https://worker.example/a.png' + (query || ''))
    const result = await handle(req, env, mockUser, async () => new Response('img', {
      headers: { 'Content-Type': 'image/png', 'Cache-Control': policy, ...extra }
    }))
    assert.equal(result.headers.get('Cache-Control'), 'no-store')
    assert.equal(result.headers.get('X-Avatar-Memory-Cache'), allowed ? '300' : null)
  }
})
