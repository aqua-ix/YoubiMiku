import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createApp } from '../src/index.ts'

const env = {
  PROJECT_ID: 'project', ACCOUNT_ID: 'account', GATEWAY_ID: 'gateway',
  AIG_TOKEN: 'gateway-secret', CHAT_ENABLED: 'true', APP_ID: 'app', PROJECT_NUMBER: '123',
  SYSTEM_PROMPT: 'persona', MODEL: 'model',
  TOUCH_LIMIT: { limit: async () => ({ success: true }) },
  CHAT_LIMIT: { limit: async ({ key }: { key: string }) => ({ success: key === 'user' }) },
}
const body = { memoryEnabled: false, characterId: 'miku', history: [{ input: '昨日', reply: '夜' }], input: '今日' }
const verify = async (token: string) => token
function post(app: ReturnType<typeof createApp>, payload: unknown = body, token = 'user') {
  return app.request('https://example.org/v1/chat', {
    method: 'POST', headers: { Authorization: 'Bearer ' + token, 'X-Firebase-AppCheck': 'check', 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  }, env)
}

test('requires valid token, enforces input and user limits before forwarding', async () => {
  let calls = 0
  const send = async () => { calls++; return new Response() }
  assert.equal((await post(createApp(undefined, send))).status, 401)
  const app = createApp(verify, send)
  assert.equal((await post(app, body, 'blocked')).status, 429)
  for (const extra of [{ model: 'override' }, { characterId: 'unknown' }, { input: ' ' },
    { input: 'a'.repeat(2001) }, { history: Array(7).fill(body.history[0]) }]) {
    assert.equal((await post(app, { ...body, ...extra })).status, 400)
  }
  assert.equal(calls, 0)
})

test('sends ordered messages and server credentials, streams SSE unchanged', async () => {
  const stream = 'data: [DONE]\n\n'
  const app = createApp(verify, async (url, init) => {
    assert.equal(url, 'https://gateway.ai.cloudflare.com/v1/account/gateway/openai/chat/completions')
    const headers = new Headers(init?.headers)
    assert.equal(headers.get('Authorization'), null)
    assert.equal(headers.get('cf-aig-authorization'), 'Bearer gateway-secret')
    assert.equal(headers.get('cf-aig-collect-log'), 'false')
    const request = JSON.parse(String(init?.body))
    assert.equal(request.model, 'model')
    assert.match(request.messages[0].content, /返信・返事候補・メモリーすべて/)
    assert.deepEqual(request.messages.slice(1).map((m: {content: string}) => m.content), ['昨日','夜','今日'])
    return new Response(stream, { headers: { 'content-type': 'text/event-stream' } })
  })
  const result = await post(app)
  assert.equal(result.status, 200)
  assert.equal(await result.text(), stream)
})

test('hides provider error details', async () => {
  const app = createApp(verify, async () => new Response('secret', { status: 403 }))
  const response = await post(app)
  assert.equal(response.status, 502)
  assert.equal(await response.text(), '')
})

test('disabled chat, missing App Check and legacy avatar paths never reach AI', async () => {
  const app = createApp(verify, async () => { throw new Error('unexpected fetch') })
  const url = 'https://example.org/v1/chat'
  const init = { method: 'POST', headers: { Authorization: 'Bearer user' } }
  assert.equal((await app.request(url, init, env)).status, 401)
  assert.equal((await app.request(url, init, {...env, CHAT_ENABLED:'false'})).status, 503)
  assert.equal((await app.request('/avatar', {}, env)).status, 404)
})

test('checks both signed tokens against the configured Android app and Firebase project', async () => {
  const { generateKeyPair, SignJWT } = await import('jose')
  const { authenticate } = await import('../src/index.ts')
  const user = await generateKeyPair('RS256')
  const device = await generateKeyPair('RS256')
  const sign = (key: CryptoKey, iss: string, aud: string, sub: string) =>
    new SignJWT({ auth_time: Math.floor(Date.now() / 1000) })
      .setProtectedHeader({ alg: 'RS256', typ: 'JWT' }).setIssuedAt().setExpirationTime('5m')
      .setIssuer(iss).setAudience(aud).setSubject(sub).sign(key)
  const token = await sign(user.privateKey, 'https://securetoken.google.com/project', 'project', 'test')
  const check = await sign(device.privateKey, 'https://firebaseappcheck.googleapis.com/123', 'projects/123', 'app')
  const getKey = async () => user.publicKey
  const appKey = async () => device.publicKey
  assert.equal(await authenticate(token, check, env, getKey, appKey),'test')
  assert.equal(await authenticate(token, check, {...env, APP_ID:"another", PREVIEW_APP_ID:"app"}, getKey, appKey), "test")
  await assert.rejects(authenticate(token, check, {...env, APP_ID:'another'},getKey, appKey))
  await assert.rejects(authenticate(token, check, {...env, PROJECT_ID:'another'},getKey, appKey))
})

test('selects a server-defined persona for each allowed character', async () => {
  for (const [characterId, name] of Object.entries({ miku: '初音ミク', rin: '鏡音リン', len: '鏡音レン' })) {
    const app = createApp(verify, async (_, init) => {
      const system = JSON.parse(String(init?.body)).messages[0]
      assert.equal(system.role, 'system')
      assert.ok(system.content.startsWith('あなたは' + name + '。'))
      assert.ok(system.content.includes(env.SYSTEM_PROMPT))
      assert.match(system.content, /タメ口.*敬語.*です・ます/)
      return new Response('data: [DONE]', { headers: { 'content-type': 'text/event-stream' } })
    })
    assert.equal((await post(app, { ...body, characterId })).status, 200)
  }
})

test('touches use a fixed action and have their own per-user quota', async () => {
  let calls = 0
  const app = createApp(verify, async (_, init) => {
    calls++
    const messages = JSON.parse(String(init?.body)).messages
    assert.equal(messages.at(-1).content, 'ユーザーがあなたの頭をなでた。')
    return new Response('data: [DONE]\n\n', {headers:{'content-type':'text/event-stream'}})
  })
  const payload = { ...body, input: undefined, touch: 'stroke_head' }
  assert.equal((await post(app, {...body, touch:'stroke_head'})).status, 400)
  assert.equal((await post(app, payload)).status, 200)
  const invalid = {...payload, touch:'invalid'}
  assert.equal((await post(app, invalid)).status, 400)
  const denied = await app.request('https://example.org/v1/chat', {
    method:'POST', headers: {Authorization:'Bearer user', 'X-Firebase-AppCheck':'check','Content-Type':'application/json'},
    body:JSON.stringify(payload),
  }, {...env, TOUCH_LIMIT:{limit:async ({key}: {key:string}) => ({success:key !== 'user'})}})
  assert.equal(denied.status, 429)
  assert.equal(calls, 1)
})

test('touch-only requests describe the precise region without a chat message', async () => {
  const {input, ...base} = body
  const sent: string[] = []
  const app = createApp(verify, async (_, init) => {
    sent.push(JSON.parse(String(init?.body)).messages.at(-1).content)
    return new Response('data: [DONE]\n\n', {headers:{'content-type':'text/event-stream'}})
  })
  for (const [key, label] of Object.entries({chest:'胸', belly:'お腹', arm:'腕', leg:'脚', shoulder:'肩', hair:'髪', foot:'足先'})) {
    const response = await app.request('https://example.org/v1/chat', {
      method:'POST', headers: {Authorization:'Bearer user','X-Firebase-AppCheck':'check','Content-Type':'application/json'},
      body:JSON.stringify({...base,touch:'tap_'+key}),
    }, env)
    assert.equal(response.status, 200)
    assert.equal(sent.pop(), 'ユーザーがあなたの'+label+'を軽くタップした。')
  }
})

test('strict reply schema allows evidence-backed memory only for opted-in chat', async () => {
  const formats = []
  for (const extra of [{memoryEnabled:true}, {memoryEnabled:false}, {memoryEnabled:true,input:undefined,touch:'tap_head'}]) {
    let payload
    const app = createApp(verify, async (_, init) => {
      payload = JSON.parse(String(init?.body))
      return new Response('data: [DONE]\n\n', {headers:{'content-type':'text/event-stream'}})
    })
    const res = await post(app, {...body,...extra})
    assert.equal(res.status, 200)
    assert.ok(payload)
    const request = payload as {response_format: {type:string,json_schema:{strict:boolean,schema:any}},stream:boolean}
    assert.equal(request.stream, true)
    assert.equal(request.response_format.type, 'json_schema')
    const { strict, schema } = request.response_format.json_schema
    assert.equal(strict, true)
    assert.equal(schema.additionalProperties, false)
    assert.deepEqual(schema.required, ['reply','expression','motion','topics','memory'])
    assert.deepEqual(schema.properties.topics, {type:'array', items:{type:'string'}, maxItems:3})
    assert.deepEqual(schema.properties.motion.enum, ['wave','nod','curious','cheer','listen','shy','glance','stretch','bow','welcome','lookup','breathe'])
    const prompt: string = (payload as {messages: {content:string}[]}).messages[0].content
    assert.match(prompt, /ユーザー本人がそのまま送る返事/)
    assert.match(prompt, /その問いに直接答える/)
    assert.equal(prompt.includes('好きな季節は？'), extra.memoryEnabled && !extra.touch)
    formats.push(schema.properties.memory)
  }
  assert.deepEqual(formats[0].anyOf[0].required, ['fact','evidence'])
  assert.deepEqual(formats.slice(1), [{type:'null'}, {type:'null'}])
})
