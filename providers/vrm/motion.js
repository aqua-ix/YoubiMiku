// All timings are seconds. Keep neutral intervals between expressive gestures.
const smooth = x => {
  const t = Math.max(0, Math.min(1, x))
  return t * t * (3 - 2 * t)
}
const envelope = (t, duration, attack, release) =>
  smooth(t / attack) * smooth((duration - t) / release)

export function eyelids(t) {
  return envelope(t, .245, .072, .128)
}

const gestures = {
  wave: 2.55, nod: 1.65, curious: 2.5, delight: 2.2, shy: 2.6,
  thinking: Infinity, listen: 2.4, glance: 2.8, stretch: 3.3, concern: 2.4,
  bow: 2.45, welcome: 2.85, study: 3.8, sway: 4.1, cheer: 2.8, breathe: 4.4, lookup: 3.2, shoulderRoll: 3.6
}
const idle = ['lookup', 'breathe', 'nod', 'glance', 'curious', 'stretch', 'listen']
const working = ['study', 'nod', 'sway', 'glance', 'cheer', 'breathe', 'listen', 'lookup', 'shoulderRoll', 'stretch', 'welcome']
const milestones = new Map([
  ['start', 'wave'], ['quarter', 'nod'], ['half', 'shoulderRoll'],
  ['three_quarters', 'cheer'], ['final_minute', 'delight']
])
const expressions = ['angry', 'happy', 'sad', 'relaxed', 'surprised', 'shy', 'aa', 'oh', 'blink']

export function createMotion(vrm, compact, random = Math.random) {
  const bones = {}
  for (const name of ['spine','chest','neck','head','leftUpperArm','rightUpperArm',
    'leftLowerArm','rightLowerArm','leftHand','rightHand']) {
    bones[name] = vrm.humanoid.getNormalizedBoneNode(name)
  }
  const manager = vrm.expressionManager
  const available = expressions.filter(name => manager?.getExpression(name))
  let time = 0, blinkAt = 1.7 + random() * 1.5
  let nextIdle = 3 + random() * 2, lastIdle = null
  let current = null, queued = null, cue = 'idle'
  let bag = []
  function queue(name, expression = name) {
    if (!Object.prototype.hasOwnProperty.call(gestures, name)) return
    queued = { name, expression }
    if (current && current.stop === Infinity) current.stop = time
  }
  function setCue(value, motion) {
    if (value === cue && !motion) return
    if (milestones.has(value) !== milestones.has(cue)) bag = []
    if (cue === 'thinking') {
      if (queued?.name === 'thinking') queued = null
      if (current?.name === 'thinking') current.stop = time
    }
    cue = value
    if (motion) {
      if (current) current.stop = Math.min(current.stop, time)
      return queue(motion, value)
    }
    if (milestones.has(value)) return queue(milestones.get(value))
    if (value === 'paused') return queue('breathe')
    if (value === 'complete') return queue('stretch')
    if (value !== 'idle') queue(value)
  }
  function update(dt) {
    time += dt
    if (current && (time >= current.start + gestures[current.name] ||
        time >= current.stop + .36)) {
      current = null
      nextIdle = time + (milestones.has(cue) ? 4 + random() * 6 : 2 + random() * 3)
    }
    if (!current && !queued && time >= nextIdle && (!compact || milestones.has(cue))) {
      if (!bag.length) {
        bag = (milestones.has(cue) ? working : idle).slice()
      }
      let pick = Math.floor(random() * bag.length)
      if (bag[pick] === lastIdle && bag.length > 1) pick = (pick + 1) % bag.length
      queue(bag.splice(pick, 1)[0])
    }
    // A block override on even a tiny happy weight disables the VRM blink.
    // Finish an ongoing blink before entering a pose and defer blinks during it.
    if (!current && queued && eyelids(time - blinkAt) === 0) {
      current = { ...queued, start: time, stop: Infinity, side: random() < .5 ? 1 : -1 }
      lastIdle = current.name
      queued = null
    }
    const name = current?.name
    const t = current ? time - current.start : 0
    const stretching = name === 'stretch'
    const amount = current ? envelope(t, gestures[name], stretching ? 1.05 : .46, stretching ? .95 : .58) *
      (1 - smooth((time - current.stop) / .36)) : 0
    const side = current?.side ?? 1
    const face = {}
    const breath = Math.sin(time * 1.63) + .22 * Math.sin(time * 2.4)
    let tilt = .022 * Math.sin(time * 1.12)
    let yaw = .03 * Math.sin(time * .87)
    let pitch = -.012 * breath
    let lean = .018 * Math.sin(time * .94)
    let wave = 0, open = 0, pump = 0, roll = 0, bow = 0
    switch (name) {
      case 'bow': {
        const dip = amount * Math.sin(Math.PI * t / gestures.bow)
        bow = .34 * dip
        pitch += .16 * dip
        open = -.12 * dip
        break
      }
      case 'welcome':
        open = 1.14 * amount
        bow = -.07 * amount
        tilt += side * .08 * amount
        break
      case 'study':
        bow = .09 * amount
        pitch += .18 * amount
        yaw += side * amount * (.09 + .06 * Math.sin(3 * t))
        break
      case 'sway':
        lean += amount * .082 * Math.sin(2.7 * t)
        tilt -= amount * .12 * Math.sin(2.7 * t - .45)
        break
      case 'cheer':
        pump = amount * (.88 + .12 * Math.sin(6 * t))
        tilt += .09 * amount
        break
      case 'breathe':
        open = .32 * amount * Math.sin(Math.PI * t / gestures.breathe)
        pitch -= .32 * open
        bow = -.18 * open
        break
      case 'lookup':
        pitch -= amount * .21
        yaw += side * amount * .24
        tilt -= side * amount * .1
        break
      case 'shoulderRoll':
        roll = amount * Math.sin(t * 3.5)
        open = amount * (.24 - .15 * Math.cos(t * 3.5))
        tilt += side * roll * .095
        break
      case 'wave':
        wave = amount
        lean -= amount * .075
        tilt += amount * .12
        break
      case 'nod':
        pitch += amount * (.08 + .11 * Math.sin(t * 6.6 - 2))
        break
      case 'curious':
        tilt += side * .22 * amount
        yaw -= side * .12 * amount
        break
      case 'delight':
        tilt += amount * .15
        pitch -= amount * .08
        open = amount * .42
        break
      case 'shy':
        yaw += side * amount * .29
        pitch += amount * .14
        tilt += side * .095 * amount
        break
      case 'thinking':
        // Keep blinking while looking slightly up and to one side.
        tilt += side * amount * (.12 + .035 * Math.sin(2.2 * t))
        yaw -= side * amount * (.16 + .06 * Math.sin(1.4 * t))
        pitch -= amount * (.095 + .035 * Math.cos(2 * t))
        lean += side * amount * .025
        break
      case 'listen':
        tilt -= side * amount * .14
        pitch += amount * .065
        break
      case 'glance':
        yaw += side * amount * .33
        pitch -= amount * .09
        lean -= side * amount * .05
        break
      case 'stretch':
        // Sweep from arms down to a high V, then reach through the torso.
        open = amount * 2.48
        bow = -.085 * amount
        pitch -= amount * .14
        lean += side * .085 * amount * smooth((t - 1) / .7)
        break
      case 'concern':
        tilt += amount * .13
        pitch += amount * .08
        break
    }
    switch (current?.expression) {
      case 'sway':
        face.relaxed = .38 * amount
        break
      case 'cheer':
        face.happy = amount
        face.aa = .15 * amount
        break
      case 'breathe':
        face.relaxed = open * 2
        break
      case 'lookup':
        face.oh = amount * .12
        break
      case 'wave':
        face.happy = amount
        face.aa = amount * .18
        break
      case 'nod':
        face.relaxed = amount * .23
        break
      case 'curious':
        face.surprised = amount * .86
        face.oh = amount * .22
        break
      case 'delight':
        face.happy = amount
        face.aa = amount * .28
        break
      case 'shy':
        face.shy = amount * .8
        if (!available.includes('shy')) face.relaxed = amount * .4
        break
      case 'listen':
        face.relaxed = amount * .35
        break
      case 'stretch':
        face.relaxed = amount * .85
        break
      case 'concern':
        face.sad = amount * .58
        break
    }
    const expressive = Object.values(face).some(weight => weight > 0)
    if (expressive && blinkAt <= time) blinkAt = time + .35 + random() * .45
    if (time > blinkAt + .245) blinkAt = time + 2.1 + random() * 3.6
    face.blink = expressive ? 0 : eyelids(time - blinkAt)
    for (const key of available) manager.setValue(key, face[key] ?? 0)
    bones.spine.rotation.set(bow + .014 * breath, -.13 * yaw, lean)
    const neck = bones.neck ?? bones.head
    neck.rotation.set(pitch, yaw, tilt)
    if (bones.chest) bones.chest.rotation.x = .009 * breath
    bones.leftUpperArm.rotation.z = -1.24 + open + wave * .12 + pump * .18 + .018 * breath
    bones.leftUpperArm.rotation.y = -1.47 * wave - 1.28 * pump + .22 * roll
    bones.rightUpperArm.rotation.z = 1.24 - open - pump * .18 - .018 * breath
    bones.rightUpperArm.rotation.y = 1.28 * pump - .22 * roll
    bones.rightLowerArm.rotation.z = -2.35 * pump
    bones.leftLowerArm.rotation.set(0, -.04 * wave, 2.35 * pump + wave * (2.55 + .13 * Math.sin(t * 10)))
    bones.leftHand.rotation.y = wave * .31 * Math.sin(t * 10 - .55)
    vrm.update(dt)
    return name
  }
  return { update, setCue, setCompact(value) { compact = value } }
}
