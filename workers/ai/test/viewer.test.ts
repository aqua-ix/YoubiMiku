import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createViewer } from '../src/viewer.ts'

test('only the authenticated root can serve viewer assets', async () => {
  const app = createViewer(async proof => proof === 'valid' ? Math.floor(Date.now()/1000)+3600 : 0)
  let reads = 0
  const env = { SESSION_KEY: 'a'.repeat(64), APP_ID: 'app', PROJECT_NUMBER: '123',
    ASSETS: { fetch: async (request: Request) => {
      assert.equal(new URL(request.url).pathname, '/index.html')
      assert.equal(request.headers.has('cookie'), false)
      reads++
      return new Response('viewer')
    } } }
  const origin = 'https://example.org'
  const issue = (proof: string) => app.request(origin+'/session', {
    method:'POST', headers: { 'X-Firebase-AppCheck': proof },
  }, env)
  const read = (cookie: string, path = '/') => app.request(origin+path, { headers: { cookie } }, env)
  assert.equal((await issue('invalid')).status, 401)
  const session = await issue('valid')
  assert.equal(session.status, 204)
  const header = session.headers.get('set-cookie')!
  for (const option of ['HttpOnly','Secure','SameSite=Strict','Max-Age=900','Path=/']) assert.ok(header.includes(option))
  const cookie = header.split(';')[0]
  assert.equal((await read('')).status, 401)
  assert.equal((await read(cookie+'x')).status, 401)
  assert.equal((await read('', '/index.html')).status, 404)
  assert.equal(reads, 0)
  const page = await read(cookie)
  assert.equal(page.headers.get('cache-control'), 'private, no-store')
  assert.equal(await page.text(), 'viewer')
  env.SESSION_KEY = 'b'.repeat(64)
  assert.equal((await read(cookie)).status, 401)
})
