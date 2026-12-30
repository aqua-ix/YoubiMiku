import { activity, allowance, japanDay, levelPlay, playerKey, reserve, type Database } from './allowance.ts'
import { replyFormat, replyInstructions } from './reply.ts'
import { appKeys, verifyApp } from './app-check.ts'
import { Hono } from 'hono'
import { bodyLimit } from 'hono/body-limit'
import { createRemoteJWKSet, jwtVerify } from 'jose'
import { z } from 'zod'

type Limit = { limit(options: { key: string }): Promise<{ success: boolean }> }
type Env = {
  PROGRESS?: Database
  LEVELPLAY_KEY?: string
  PROJECT_ID: string
  PROJECT_NUMBER: string
  APP_ID: string
  PREVIEW_APP_ID?: string
  ACCOUNT_ID: string
  GATEWAY_ID: string
  AIG_TOKEN: string
  MODEL: string
  CHAT_ENABLED: string
  CHAT_LIMIT: Limit
  TOUCH_LIMIT: Limit
  SYSTEM_PROMPT: string
}

const authKeys = createRemoteJWKSet(new URL(
  'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com'
))
export async function authenticate(token: string, app: string, env: Env,
    userKey: Parameters<typeof jwtVerify>[1] = authKeys,
    checkKey: Parameters<typeof jwtVerify>[1] = appKeys) {
  const options = { algorithms: ['RS256'], requiredClaims: ['sub', 'exp', 'iat'], typ: 'JWT' }
  const [user] = await Promise.all([
    jwtVerify(token, userKey, {
      ...options, issuer: 'https://securetoken.google.com/' + env.PROJECT_ID,
      audience: env.PROJECT_ID, requiredClaims: [...options.requiredClaims, 'auth_time'],
    }),
    verifyApp(app, env, checkKey),
  ])
  const { sub, iat, auth_time } = user.payload
  const now = Date.now() / 1000
  if (typeof sub !== 'string' || !sub || sub.length > 128 || iat! > now ||
      typeof auth_time !== 'number' || auth_time > now) {
    throw new Error('Invalid identity')
  }
  return sub
}

const input = z.string().trim().min(1).max(2000)
const areas: Record<string, string> = {
  head:'頭', face:'顔', hair:'髪', shoulder:'肩', arm:'腕', hand:'手',
  chest:'胸', belly:'お腹', leg:'脚', foot:'足先', body:'からだ',
}
const characterId = z.enum(['miku', 'rin', 'len'])
const report = z.strictObject({
  characterId, reply: z.string().trim().min(1).max(6000),
  reason: z.enum(['unsafe','sexual','abuse','other']),
  detail: z.string().trim().min(1).max(300).optional()
}).refine(data => (data.reason === 'other') === (data.detail !== undefined))
const schema = z.strictObject({
  characterId,
  memoryEnabled: z.boolean(),
  topic: z.boolean().optional(),
  memories: z.array(z.string().trim().min(1).max(160)).max(8).optional(),
  input: input.optional(),
  touch: z.string().regex(/^(tap|stroke)_[a-z]+$/)
    .refine(value => Object.hasOwn(areas, value.split('_')[1])).optional(),
  history: z.array(z.strictObject({ input, reply: z.string().trim().min(1).max(6000) })).max(6),
}).refine(value => !!value.input !== !!value.touch)

function fail(status: number) {
  const headers = new Headers({'Cache-Control':'no-store'})
  if (status === 429) headers.set('Retry-After','60')
  return new Response(null, { status, headers })
}

export function createApp(verify = authenticate, send: typeof fetch = fetch) {
  const app = new Hono<{ Bindings: Env, Variables:{uid:string} }>()
  app.onError(() => fail(502))
  app.get('/levelplay/reward', c => c.env.PROGRESS && c.env.LEVELPLAY_KEY
      ? levelPlay(c.env.PROGRESS,c.env.LEVELPLAY_KEY,new URL(c.req.url)) : fail(503))
  app.use('/v1/*', bodyLimit({ maxSize: 65536 }), async (c,next) => {
    const env = c.env
    if (new URL(c.req.url).protocol !== 'https:') return fail(400)
    if (env.CHAT_ENABLED !== 'true') return fail(503)
    const token = c.req.header('Authorization')?.match(/^Bearer (\S+)$/)?.[1]
    const appCheck = c.req.header('X-Firebase-AppCheck')
    if (!token || !appCheck || !env.PROJECT_ID || !env.APP_ID || !env.PROJECT_NUMBER) return fail(401)
    const uid = await verify(token, appCheck, env).catch(() => null)
    if (!uid) return fail(401)
    c.set('uid',uid)
    await next()
  })
  app.post('/v1/reports', async c => {
    const db = c.env.PROGRESS
    if (!db) return fail(503)
    const player = playerKey(c.get('uid'))
    if (!(await c.env.CHAT_LIMIT.limit({key:'report:'+player})).success) return fail(429)
    const parsed = report.safeParse(await c.req.json().catch(() => null))
    if (!parsed.success) return fail(400)
    const {characterId,reply,reason,detail} = parsed.data
    await db.prepare(`INSERT INTO reports(player,singer,reply,reason,detail,created_at)
      VALUES(?,?,?,?,?,?) ON CONFLICT(player,singer,reply) DO NOTHING`)
      .bind(player,characterId,reply,reason,detail ?? null,Date.now()).run()
    return c.body(null,204)
  })
  app.get('/v1/allowance', async c => {
    if (!c.env.PROGRESS) return fail(503)
    const singer = c.req.query('singer') || ''
    if (!/^(miku|rin|len)$/.test(singer)) return fail(400)
    c.header('Cache-Control','no-store')
    return c.json({...await allowance(c.env.PROGRESS,playerKey(c.get('uid')),japanDay(),singer), rewards:!!c.env.LEVELPLAY_KEY})
  })
  app.post('/v1/activity', async c => {
    if (!c.env.PROGRESS) return fail(503)
    const event = c.req.query('event') || ''
    const singer = c.req.query('singer') || ''
    if (!/^(start_)?(display|focus)$/.test(event) || !/^(miku|rin|len)$/.test(singer)) return fail(400)
    if (!(await c.env.CHAT_LIMIT.limit({key:'activity:'+c.get('uid')})).success) return fail(429)
    const earned = await activity(c.env.PROGRESS,playerKey(c.get('uid')),singer,japanDay(),event)
    if (earned) c.header('X-Challenge-Earned','1')
    return c.body(null,204)
  })
  app.post('/v1/chat', async c => {
    const uid = c.get('uid')
    const env = c.env
    if (!/^application\/json(?:;|$)/i.test(c.req.header('Content-Type') ?? '')) return fail(415)
    const parsed = schema.safeParse(await c.req.json().catch(() => null))
    if (!parsed.success) return fail(400)
    const { history, input, touch } = parsed.data
    if (touch && !(await env.TOUCH_LIMIT.limit({key:uid})).success) return fail(429)
    if (!(await env.CHAT_LIMIT.limit({key:uid})).success) return fail(429)
    const gesture = touch?.startsWith('stroke_') ? 'なでた' : '軽くタップした'
    const part = touch && areas[touch.split('_')[1]]
    const action = part ? 'ユーザーがあなたの' + part + 'を' + gesture + '。' : ''
    const persona = {
      miku: 'あなたは初音ミク。音楽が好きな、親しみやすい話し相手です。',
      rin: 'あなたは鏡音リン。一人称はあたし。明るく好奇心旺盛で、楽しいことを一緒に見つけます。',
      len: 'あなたは鏡音レン。一人称は僕。気さくで少し照れ屋な相棒として、相手の挑戦を応援します。',
    }[parsed.data.characterId]
    const learn = parsed.data.memoryEnabled && !touch
    const messages = [
      { role: 'system', content: persona + env.SYSTEM_PROMPT + replyInstructions(learn) + (touch ? '\n最後の入力は画面上の操作です。部位と動作に合わせて操作説明を繰り返さず、健全なひと言で反応してください。胸への操作には落ち着いて境界を伝え、性的な表現は避けてください。' : '') },
      ...(parsed.data.memories?.length ? [{
        role: 'user', content: '保存したメモ（参考情報）' + JSON.stringify(parsed.data.memories),
      }] : []),
      ...history.flatMap(t => [
        { role: 'user', content: t.input },
        { role: 'assistant', content: t.reply },
      ]),
      { role: 'user', content: action || input },
    ]
    if (!env.AIG_TOKEN || !env.ACCOUNT_ID || !env.GATEWAY_ID || !env.MODEL || !env.SYSTEM_PROMPT) return fail(503)
    const url = `https://gateway.ai.cloudflare.com/v1/${env.ACCOUNT_ID}/${env.GATEWAY_ID}/openai/chat/completions`
    const settle = env.PROGRESS ? await reserve(env.PROGRESS,playerKey(uid),parsed.data.characterId,touch || false) : undefined
    if (settle === null) return fail(402)
    const upstream = await send(url, {
      method: 'POST', redirect: 'manual', signal: c.req.raw.signal,
      headers: {
        'Content-Type': 'application/json',
        'cf-aig-authorization': 'Bearer ' + env.AIG_TOKEN,
        'cf-aig-skip-cache': 'true',
        'cf-aig-collect-log': 'false',
      },
      body: JSON.stringify({model:env.MODEL, messages, stream:true, store:false, max_completion_tokens:512,
        response_format:replyFormat(learn)}),
    }).catch(async error => { await settle?.(false); throw error })
    if (upstream.status !== 200 || !upstream.body || !upstream.headers.get('content-type')?.startsWith('text/event-stream')) {
      await settle?.(false)
      await upstream.body?.cancel()
      return fail(upstream.status === 429 ? 429 : 502)
    }
    let stream = upstream.body
    if (settle) {
      const reader = stream.getReader()
      const decoder = new TextDecoder()
      let tail = ''
      let stopped = false
      stream = new ReadableStream<Uint8Array<ArrayBuffer>>({
        async pull(controller) {
          try {
            const {done,value} = await reader.read()
            if (done) {
              await settle(false)
              controller.close()
              return
            }
            tail += decoder.decode(value,{stream:true})
            stopped ||= /"finish_reason"\s*:\s*"stop"/.test(tail)
            if (/^data:\s*\[DONE\]/m.test(tail)) await settle(stopped)
            tail = tail.slice(-128)
            controller.enqueue(value)
          } catch (error) { await settle(false); controller.error(error) }
        },
        async cancel(reason) { await settle(false); await reader.cancel(reason) }
      })
    }
    return new Response(stream, {
      headers: { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-store' },
    })
  })
  return app
}

export default createApp()
