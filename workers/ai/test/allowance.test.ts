import { test } from 'node:test'
import assert from 'node:assert/strict'
import { DatabaseSync } from 'node:sqlite'
import { readFileSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { bondLevel, activity, dailyGoals, matchesGesture, allowance, reserve, japanDay, levelPlay, playerKey, type Database } from '../src/allowance.ts'
test('logarithmic bond thresholds cap at level 100', () => {
  for (const [level, points] of [[2,100],[3,210],[4,326],[10,1085],[50,6987],[100,15082]]) {
    assert.equal(bondLevel(points-1),level-1)
    assert.equal(bondLevel(points),level)
  }
  assert.equal(bondLevel(99999),100)
})
function database(): Database {
  const db = new DatabaseSync(':memory:')
  db.exec(readFileSync(new URL('../migrations/0001_progress.sql',import.meta.url),'utf8'))
  return {prepare(sql:string) {
    const statement=db.prepare(sql)
    let values:(number|string)[]=[]
    return {
      bind(...args:(number|string)[]) { values=args; return this },
      async first<T>() {return (statement.get(...values) as T) ?? null},
      async run(){return {meta:{changes:Number(statement.run(...values).changes)}}}
    }
  }}
}
test('daily limit is per character, touch has a separate cap and failed streams refund', async()=>{
  const db=database()
  const use=async(touch=false, success=true)=>{
    const settle=await reserve(db,'user','rin',touch ? 'tap_head' : false)
    assert.ok(settle)
    await settle(success)
    await settle(false)
  }
  await use(false,false)
  for(let i=0;i<10;i++) await use()
  assert.equal((await allowance(db,"user",japanDay(),'rin')).remaining,15)
  for(let i=0;i<25;i++) await use()
  assert.equal(await reserve(db,'user','rin',false),null)
  assert.equal((await allowance(db,'user',japanDay(),'len')).remaining,10)
  for(let i=0;i<20;i++) await use(true)
  assert.equal(await reserve(db,'user','rin','tap_head'),null)
  const state=await allowance(db,'user',japanDay(),'rin')
  assert.equal(state.free,32)
  assert.equal(state.remaining,7)
  assert.equal((await allowance(db,'user','tomorrow','rin')).remaining,32)
})
test('only signed LevelPlay events grant credit, once per event up to five', async()=>{
  const db=database(), player=playerKey('test'), key='fixture'
  async function award(event:string,valid=true){
    const stamp=String(Date.now())
    const sig=createHash('md5').update(stamp+event+player+'5'+(valid?key:'wrong')).digest('hex')
    return levelPlay(db,key,new URL('https://example.org/?'+new URLSearchParams({timestamp:stamp,eventId:event,userid:player,rewards:'5',signature:sig})))
  }
  assert.equal((await award('1',false)).status,403)
  await award('1')
  assert.equal(await (await award('1')).text(),'1:OK')
  assert.equal((await allowance(db,player,japanDay(),'rin')).remaining,20)
  for(let i=2;i<=7;i++) await award(String(i))
  assert.equal((await allowance(db,player,japanDay(),'rin')).remaining,60)
})

test('verified timer and touch points are granted once',async()=>{
  const db=database(), day=japanDay(), {timer}=dailyGoals(day)
  await db.prepare('INSERT INTO affinity VALUES(?,?,446,?,0)').bind('user','rin',day).run()
  const run=async(e:string,t:number)=>activity(db,'user','rin',day,e,t)
  await run('start_'+timer,1000)
  assert.equal(await run(timer,1500),false)
  for(let i=0;i<14;i++) {
    const settle=await reserve(db,'user','rin','tap_head')
    assert.ok(settle)
    await settle(true)
  }
  const points=async()=>db.prepare('SELECT bonus FROM goals').first<{bonus:number}>()
  assert.equal((await points())?.bonus,10)
  assert.equal(await run(timer,901000),true)
  assert.equal(await run(timer,902000),false)
  assert.equal((await points())?.bonus,timer==='display'?20:40)
})

test('character free chats increase between rank thresholds, including a mission bonus', async () => {
  const db = database(), day = japanDay()
  await db.prepare('INSERT INTO affinity VALUES(?,?,0,?,0)').bind('user','rin',day).run()
  await db.prepare('INSERT INTO affinity VALUES(?,?,100,?,0)').bind('user','len',day).run()
  await activity(db,'user','rin',day,'touch')
  for (const [points, free] of [[99,10],[100,15],[209,15],[210,20],[445,25],[446,30],[1084,38],[1085,40],[1352,41],[1353,42],[2468,50],[3929,60],[6987,60],[15082,60]]) {
    await db.prepare('UPDATE affinity SET points=? WHERE singer=?').bind(points-10,'rin').run()
    const state = await allowance(db,'user',day,'rin')
    assert.equal(state.points, points)
    assert.equal(state.free, free)
    if (free === 60) assert.equal(state.nextTier, null)
    else {
      assert.ok(state.nextTier)
      assert.ok(state.nextTier.level > bondLevel(points))
      assert.equal(state.nextTier.free, free + (free < 30 ? 5 : free < 40 ? 2 : 1))
    }
  }
})

test('each character earns independent milestones and bonus chats', async()=>{
  const db=database(), day=japanDay(), {timer}=dailyGoals(day)
  for (const singer of ['miku','rin','len']) {
    await db.prepare('INSERT INTO affinity VALUES(?,?,446,?,0)').bind('user',singer,day).run()
    const read = () => allowance(db,'user',day,singer)
    assert.equal((await read()).remaining,30)
    assert.deepEqual((await read()).challenge,{replies:0,touched:false,timed:false})
    for(let i=0;i<3;i++) {
      const settle = await reserve(db,'user',singer,false)
      assert.ok(settle)
      await settle(true)
    }
    assert.equal((await db.prepare('SELECT points FROM affinity WHERE singer=?').bind(singer).first<{points:number}>())?.points,496)
    await activity(db,'user',singer,day,'start_'+timer,1000)
    const touch = await reserve(db,'user',singer,'tap_head')
    assert.ok(touch)
    await touch(true)
    assert.equal((await read()).bonusChats,0)
    assert.equal(await activity(db,'user',singer,day,timer,901000),true)
    assert.equal((await read()).bonusChats,10)
    assert.equal((await read()).remaining,37)
    assert.equal((await allowance(db,'user','tomorrow',singer)).bonusChats,0)
  }
})

test('one ad cannot be spent three times', async()=>{
  const db=database(), day=japanDay()
  await db.prepare('INSERT INTO rewarded(player,day,event) VALUES(?,?,?)').bind('user',day,'ad').run()
  for (const singer of ['miku','rin','len']) {
    await db.prepare('INSERT INTO daily(player,day,chats) VALUES(?,?,10)').bind('user:'+singer,day).run()
  }
  const refund = await reserve(db,'user','rin',false)
  assert.ok(refund)
  await refund(false)
  for(let i=0;i<10;i++) assert.ok(await reserve(db,'user','miku',false))
  assert.equal(await reserve(db,'user','len',false),null)
  assert.equal((await allowance(db,'user',day,'rin')).remaining,0)
})

test('five chats earn the beginner action once without a touch', async () => {
  const db = database()
  for (let i=1;i<=10;i++) {
    const settle = await reserve(db,'new','miku',false)
    assert.ok(settle)
    await settle(true)
    const state = await allowance(db,'new',japanDay(),'miku')
    assert.equal(state.challenge.touched,i>=5)
  }
  assert.equal((await db.prepare('SELECT bonus FROM goals').first<{bonus:number}>())?.bonus,10)
})

test('reports require authentication, reject extra data and deduplicate retries without charging chats', async () => {
  const {createApp} = await import('../src/index.ts')
  const db = database()
  const app = createApp(async token => token)
  const env = { PROJECT_ID:'p', PROJECT_NUMBER:'1', APP_ID:'a', CHAT_ENABLED:'true', PROGRESS:db,
    CHAT_LIMIT:{limit:async ({key}:{key:string})=>({success:key==='report:'+playerKey('user')})} }
  const body = {characterId:'rin',reply:'example',reason:'unsafe'}
  const send = (data:unknown,token='user') => app.request('https://example.org/v1/reports',{
    method:'POST',headers:{Authorization:'Bearer '+token,'X-Firebase-AppCheck':'check'},
    body:JSON.stringify(data)
  },env)
  assert.equal((await send(body,'')).status,401)
  assert.equal((await send(body,'blocked')).status,429)
  for(const extra of [{input:'private'},{reply:''},{reason:'bad'},{characterId:'unknown'}])
    assert.equal((await send({...body,...extra})).status,400)
  for(let i=0;i<2;i++) assert.equal((await send(body)).status,204)
  const row=await db.prepare('SELECT count(*) n,player,reason FROM reports').first<{n:number,player:string,reason:string}>()
  assert.equal(row?.n,1)
  assert.equal(row?.player,playerKey('user'))
  assert.equal(row?.reason,'unsafe')
  const other = {...body, reply:'second', reason:'other'}
  for (const detail of [undefined, '  ', 'x'.repeat(301), null]) {
    assert.equal((await send({...other,detail})).status,400)
  }
  assert.equal((await send({...body, detail:'unexpected'})).status,400)
  const detail = 'あ'.repeat(300)
  assert.equal((await send({...other,detail:' '+detail+' '})).status,204)
  const result = await db.prepare("SELECT detail FROM reports WHERE reason='other'").first<{detail:string}>()
  assert.equal(result?.detail,detail)
  assert.equal((await allowance(db,playerKey('user'),japanDay(),'rin')).remaining,10)
})

test('a level four start keeps chat-only rewards until the next day', async () => {
  const db = database(), day = japanDay()
  await db.prepare('INSERT INTO affinity VALUES(?,?,426,?,0)').bind('user','rin',day).run()
  assert.equal(await activity(db,'user','rin',day,'start_'+dailyGoals(day).timer),false)
  for (let i = 1; i <= 5; i++) {
    const settle = await reserve(db,'user','rin',false)
    assert.ok(settle)
    await settle(true)
    const state = await allowance(db,'user',day,'rin')
    assert.equal(state.beginner,true)
    assert.equal(state.bonusChats,i === 5 ? 10 : 0)
  }
  const tomorrow = await allowance(db,'user','tomorrow','rin')
  assert.equal(tomorrow.beginner,false)
  assert.equal(tomorrow.bonusChats,0)
})

test('daily variants respect unlocks, required gesture and exact duration', async () => {
  const variants = new Set<string>(), gestures = new Set<string>()
  for (let i=1;i<=28;i++) {
    const day = '2026-02-'+String(i).padStart(2,'0')
    assert.ok(matchesGesture(dailyGoals(day,5).gesture,'tap_head'))
    const {timer,minutes,gesture} = dailyGoals(day,7)
    variants.add(timer+minutes)
    gestures.add(gesture)
    const db = database()
    await db.prepare('INSERT INTO affinity VALUES(?,?,446,?,0)').bind('user','rin',day).run()
    await activity(db,'user','rin',day,'start_'+timer,1000)
    assert.equal(await activity(db,'user','rin',day,timer,999+minutes*60000),false)
    assert.equal(await activity(db,'user','rin',day,timer,1000+minutes*60000),true)
  }
  assert.equal(variants.size,6)
  assert.equal(gestures.size,5)
  assert.equal(matchesGesture('strokeHead','tap_head'),false)
  assert.equal(matchesGesture('strokeHead','stroke_hand'),false)
  assert.equal(matchesGesture('strokeHead','stroke_hair'),true)
  assert.equal(matchesGesture('tap','stroke_head'),false)
})
