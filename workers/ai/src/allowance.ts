import { createHash, timingSafeEqual } from 'node:crypto'

interface Statement {
  bind(...args: (string | number | null)[]): Statement
  first<T>(): Promise<T | null>
  run(): Promise<{meta:{changes:number}}>
}
export interface Database { prepare(sql:string): Statement }

export const playerKey = (uid:string) => createHash('sha256').update('youbimiku:'+uid).digest('hex').slice(0,32)
export const japanDay = (now=Date.now()) => new Date(now + 9*3600000).toISOString().slice(0,10)

const thresholds = [0]
for (let level = 1; level < 100; level++) {
  thresholds.push(thresholds[level-1] + Math.round(100 + 10 * Math.log2(level)))
}
export function bondLevel(points:number) {
  return thresholds.findLastIndex(start => start <= points) + 1
}

// Base chats per day at each bond level, independent of titles and daily rewards.
const chatsPerAd = 10
const missionChats = 10
const tiers = Array.from({length: 30}, (_, i) => {
  const level = i + 1
  const free = level <= 5 ? 5 + level * 5 : level <= 10 ? 20 + level * 2 : 30 + level
  return {level, free}
})

// The daily counter key includes the character. Ad credits are spent once per account.
export async function allowance(db:Database, player:string, day:string, singer:string) {
  const row = await db.prepare(`SELECT
    COALESCE(a.points,0) + COALESCE(g.bonus,0) AS points,
    CASE WHEN a.day=? THEN a.replies ELSE 0 END AS replies,
    CASE WHEN g.day=? THEN g.action ELSE 0 END AS touched,
    CASE WHEN g.day=? THEN g.timer ELSE 0 END AS timed,
    (SELECT COUNT(*) FROM rewarded WHERE player=? AND day=?) AS ads,
    COALESCE((SELECT chats FROM daily WHERE player=? AND day=?),0) AS spent,
    COALESCE((SELECT chats FROM daily WHERE player=? AND day=?),0) AS chats
    FROM (SELECT ? AS player, ? AS singer) AS profile
    LEFT JOIN affinity a USING(player,singer)
    LEFT JOIN goals g USING(player,singer)`)
    .bind(day,day,day,player,day,player+':ads',day,player+':'+singer,day,player,singer)
    .first<{points:number,ads:number,spent:number,chats:number,replies:number,touched:number,timed:number}>()
  if (!row) throw Error('No allowance')
  const level = bondLevel(row.points)
  const index = tiers.findLastIndex(tier => tier.level <= level)
  const free = tiers[index].free
  const nextTier = tiers[index + 1] ?? null
  // Subtract today's grants so leveling up does not replace an active challenge.
  const earnedToday = row.replies * 10 + (row.replies >= 3 ? 20 : 0) + row.touched + row.timed
  const startLevel = bondLevel(row.points - earnedToday)
  const beginner = startLevel < 5
  const plan = dailyGoals(day, startLevel)
  const challenge = { replies: Math.min(5,row.replies), touched: !!row.touched, timed: !!row.timed }
  const complete = beginner ? challenge.replies >= 5 : challenge.replies >= 3 && challenge.touched && challenge.timed
  const bonusChats = complete ? missionChats : 0
  const limit = free + bonusChats + Math.max(0, chatsPerAd * row.ads - row.spent)
  return {player,day,beginner,plan,points:row.points,level,free,nextTier,limit,challenge,bonusChats,remaining:Math.max(0,limit-row.chats),ads:row.ads}
}

export async function reserve(db:Database, player:string, singer:string, touch:string | false) {
  const day = japanDay()
  const column = touch ? 'touches' : 'chats'
  const before = await allowance(db,player,day,singer)
  let bucket = player + ':' + singer
  async function take(limit:number) {
    if (!limit) return false
    const result = await db.prepare(`INSERT INTO daily(player,day,${column}) VALUES(?,?,1)
      ON CONFLICT(player) DO UPDATE SET day=excluded.day,
      chats=CASE WHEN daily.day=excluded.day THEN daily.chats ELSE 0 END + excluded.chats,
      touches=CASE WHEN daily.day=excluded.day THEN daily.touches ELSE 0 END + excluded.touches
      WHERE daily.day < excluded.day OR (daily.day=excluded.day AND daily.${column}<?)`)
      .bind(bucket,day,limit).run()
    return result.meta.changes > 0
  }
  if (!await take(touch ? 20 : before.free + before.bonusChats)) {
    bucket = player + ':ads'
    if (touch || !await take(before.ads * chatsPerAd)) return null
  }
  let settled = false
  return async (ok:boolean) => {
    if (settled) return
    settled = true
    if (!ok) {
      await db.prepare(`UPDATE daily SET ${column}=${column}-1 WHERE player=? AND day=? AND ${column}>0`)
        .bind(bucket,day).run()
      return
    }
    await db.prepare(`INSERT INTO affinity(player,singer,points,day,replies)
      VALUES(?,?,10 + CASE WHEN (SELECT replies FROM affinity WHERE player=? AND singer=? AND day=?)=2 THEN 20 ELSE 0 END,?,1)
      ON CONFLICT(player,singer) DO UPDATE SET
      points=points+excluded.points,
      replies=CASE WHEN day=excluded.day THEN replies+1 WHEN day<excluded.day THEN 1 ELSE replies END,
      day=MAX(day,excluded.day)`).bind(player,singer,player,singer,day,day).run()
    if (before.challenge.touched) return
    if (before.beginner) {
      if ((await allowance(db,player,day,singer)).challenge.replies < 5) return
    } else if (!touch || !matchesGesture(before.plan.gesture,touch)) return
    await activity(db,player,singer,day,'touch')
  }
}

export async function levelPlay(db:Database, key:string, url:URL) {
  const q = url.searchParams
  const [stamp,event,user,amount,signature] = ['timestamp','eventId','userid','rewards','signature'].map(k=>q.get(k) ?? '')
  if (!key || !/^\d{10,13}$/.test(stamp) || !/^[\w-]{1,128}$/.test(event) ||
      !/^[a-f0-9]{32}$/.test(user) || amount !== '5' || !/^[a-f0-9]{32}$/i.test(signature)) return new Response(null,{status:400})
  // LevelPlay's documented S2S protocol signs the exact concatenation in this order.
  const digest = createHash('md5').update(stamp+event+user+amount+key).digest()
  if (!timingSafeEqual(digest,Buffer.from(signature,'hex'))) return new Response(null,{status:403})
  const time = Number(stamp) * (stamp.length===10 ? 1000 : 1)
  if (Math.abs(Date.now()-time)>86400000) return new Response(null,{status:400})
  const day = japanDay(time)
  await db.prepare(`INSERT OR IGNORE INTO rewarded(event,player,day)
    SELECT ?,?,? WHERE (SELECT COUNT(*) FROM rewarded WHERE player=? AND day=?)<5`)
    .bind(event,user,day,user,day).run()
  return new Response(event+':OK')
}

// Kotlin String.hashCode on ISO dates. Keep the rotation identical across clients.
export function dailyGoals(day:string, startLevel = 5) {
  let hash=0
  for (const c of day) hash=(Math.imul(31,hash)+c.charCodeAt(0))|0
  const seed = hash >>> 0
  const display = seed % 2 === 0
  const minutes = (display ? [1,2,3] : [5,10,15])[Math.floor(seed / 2) % 3]
  const gestures = startLevel >= 7 ? ['any','stroke','tap','head','strokeHead'] : ['tap','head']
  const gesture = gestures[(seed + Math.floor(seed / 6)) % gestures.length]
  return {timer:display?'display':'focus', minutes, gesture}
}

export function matchesGesture(gesture:string, touch:string) {
  const head = /_(head|hair)$/.test(touch)
  switch (gesture) {
    case 'any': return true
    case 'head': return head && touch.startsWith('tap_')
    case 'strokeHead': return head && touch.startsWith('stroke_')
    default: return touch.startsWith(gesture+'_')
  }
}

export async function activity(db:Database, player:string, singer:string, day:string, event:string, now=Date.now()) {
  const goals=dailyGoals(day)
  const begin=event==='start_'+goals.timer
  const finish=event===goals.timer
  if (!begin && !finish && event!=='touch') return
  if ((begin || finish) && (await allowance(db,player,day,singer)).beginner) return false
  const points = goals.timer==='display'?10:30
  const elapsed = goals.minutes * 60000
  // Award once per character and day, including concurrent requests.
  if (finish) {
    const result = await db.prepare(`UPDATE goals SET timer=?, bonus=bonus+?
      WHERE player=? AND singer=? AND day=? AND started>0 AND started<=?
      AND timer=0`)
      .bind(points,points,player,singer,day,now-elapsed).run()
    return result.meta.changes > 0
  }
  const bonus = begin ? 0 : 10
  await db.prepare(`INSERT INTO goals(player,singer,day,started,action,bonus)
    VALUES(?,?,?,?,?,?)
    ON CONFLICT(player,singer) DO UPDATE SET
      day=excluded.day,
      started=CASE WHEN day<>excluded.day OR started=0 THEN excluded.started ELSE started END,
      action=MAX(excluded.action,CASE WHEN day=excluded.day THEN action ELSE 0 END),
      timer=CASE WHEN day<>excluded.day THEN 0 ELSE timer END,
      bonus=bonus+excluded.bonus
      WHERE day<excluded.day OR (day=excluded.day AND (excluded.action=0 OR action=0))`)
    .bind(player,singer,day,begin?now:0,bonus,bonus).run()
}
