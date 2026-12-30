import { test } from 'node:test'
import assert from 'node:assert/strict'
import { Euler } from 'three'
import { createMotion, eyelids } from './motion.js'

function rig(compact = false, random = () => .4) {
  const bones = {}, face = {}
  const motion = createMotion({
    humanoid: { getNormalizedBoneNode: name => (bones[name] = { rotation: new Euler() }) },
    expressionManager: {
      getExpression: key => key !== 'shy',
      setValue: (key, value) => { face[key] = value }
    },
    update() {}
  }, compact, random)
  return { motion, bones, face }
}

test('eyelids close quickly, fully meet and reopen gradually even at 24fps', () => {
  assert.equal(eyelids(-1), 0)
  assert.equal(eyelids(.245), 0)
  assert.ok(eyelids(.055) > eyelids(.245 - .055))
  for (let offset = 0; offset < 1/24; offset += .001) {
    const samples = Array.from({length: 7}, (_, i) => eyelids(offset + i/24))
    assert.equal(Math.max(...samples), 1)
  }
})

test('idle and tap gestures never mask the blink expression', () => {
  for (const fps of [24, 30, 60]) {
    const { motion, face } = rig()
    let closures = 0
    for (let i = 0; i < fps * 60; i++) {
      if (i === fps * 2 || i === fps * 20) motion.setCue('delight')
      motion.update(1 / fps)
      if (face.blink === 1) closures++
      for (const [name, weight] of Object.entries(face)) {
        assert.ok(weight >= 0 && weight <= 1)
        if (name !== 'blink' && face.blink > 0) assert.equal(weight, 0)
      }
    }
    assert.ok(closures >= 7)
  }
})

test('avatar without a custom shy expression falls back and returns to neutral', () => {
  const { motion, face } = rig(true)
  motion.setCue('shy')
  for (let i = 0; i < 30; i++) motion.update(1 / 30)
  assert.ok(face.relaxed > 0)
  for (let i = 0; i < 90; i++) motion.update(1 / 30)
  assert.equal(face.relaxed, 0)
})

test('tap interrupts gently and the raised arm returns to resting position', () => {
  const { motion, bones } = rig(true)
  motion.setCue('wave')
  for (let i = 0; i < 30; i++) motion.update(1 / 30)
  const before = bones.leftLowerArm.rotation.z
  assert.ok(before > 2)
  motion.setCue('delight')
  motion.update(1 / 30)
  assert.ok(Math.abs(before - bones.leftLowerArm.rotation.z) < .15)
  for (let i = 0; i < 90; i++) motion.update(1 / 30)
  assert.equal(bones.leftLowerArm.rotation.z, 0)
})

test('focus rotates through eleven gestures even in a square viewport', () => {
  const { motion } = rig(true)
  motion.setCue('start')
  const poses = []
  let previous
  for (let frame = 0; frame < 30 * 180; frame++) {
    const pose = motion.update(1 / 30)
    if (pose && pose !== previous) poses.push(pose)
    previous = pose
  }
  assert.equal(poses[0], 'wave')
  assert.equal(new Set(poses.slice(1, 12)).size, 11)
  assert.notEqual(poses[11], poses[12])
})

test('focus milestones interrupt gestures smoothly and release both arms', () => {
  const { motion, bones } = rig()
  for (const [cue, pose] of Object.entries({
    start: 'wave', quarter: 'nod', half: 'shoulderRoll', three_quarters: 'cheer',
    final_minute: 'delight', paused: 'breathe', complete: 'stretch'
  })) {
    motion.setCue(cue)
    for (let i = 0; i < 30; i++) motion.update(1 / 30)
    assert.equal(motion.update(1 / 30), pose)
    if (pose === 'cheer') assert.ok(bones.rightLowerArm.rotation.z < -1)
    else assert.ok(bones.rightLowerArm.rotation.z === 0)
  }
})

test('thinking lasts through long waits, keeps blinking and releases on cancellation', () => {
  const { motion, bones, face } = rig(true)
  motion.setCue('thinking')
  let blinks = 0
  for (let i = 0; i < 600; i++) {
    assert.equal(motion.update(1 / 30), 'thinking')
    if (face.blink === 1) blinks++
  }
  assert.ok(blinks > 1)
  assert.ok(Math.abs(bones.neck.rotation.z) > .05)
  motion.setCue('idle')
  for (let i = 0; i < 15; i++) motion.update(1 / 30)
  assert.ok(Math.abs(bones.neck.rotation.z) < .03)
  motion.setCue('thinking')
  motion.setCue('idle')
  assert.notEqual(motion.update(.01), 'thinking')
})

test('reply expression is independent of the gesture and ends with it', () => {
  const { motion, face } = rig(true)
  motion.setCue('thinking')
  motion.update(.1)
  motion.setCue('concern', 'wave')
  motion.update(.4)
  assert.equal(motion.update(.6), 'wave')
  assert.ok(face.sad > 0)
  assert.equal(face.happy, 0)
  motion.update(2.1)
  assert.equal(face.sad, 0)
  motion.setCue('delight', 'nod')
  motion.update(.1)
  assert.equal(motion.update(.6), 'nod')
  assert.ok(face.happy > 0)
})

test('reused model accepts touch without restarting the timer', () => {
  const { motion } = rig()
  motion.setCompact(true)
  motion.setCue('idle')
  assert.ok(!motion.update(.01))
  motion.setCompact(false)
  motion.setCue('start')
  assert.equal(motion.update(.1), 'wave')
  motion.setCue('start', 'cheer')
  assert.equal(motion.update(.5), 'cheer')
  motion.setCue('start')
  assert.ok(!motion.update(3))
  const poses = new Set()
  for (let i = 0; i < 3600; i++) poses.add(motion.update(1/30))
  assert.ok(poses.has('study'))
  assert.ok(!poses.has('wave'))
})

test('idle never selects shy, but a reply can request it', () => {
  const { motion } = rig()
  const poses = new Set()
  for (let i = 0; i < 60 * 60; i++) poses.add(motion.update(1/60))
  assert.ok(poses.has('stretch'))
  assert.ok(!poses.has('shy'))
  motion.setCue('shy', 'shy')
  for (let i = 0; i < 30; i++) motion.update(1/60)
  assert.equal(motion.update(1/60), 'shy')
})

test('stretch raises both arms above the shoulders and releases smoothly', () => {
  const { motion, bones } = rig(true)
  motion.setCue('nod', 'stretch')
  for (let i = 0; i < 210; i++) {
    const previous = bones.leftUpperArm.rotation.z
    motion.update(1/60)
    if (i) assert.ok(Math.abs(bones.leftUpperArm.rotation.z - previous) < .08)
    if (i >= 66 && i <= 138) {
      assert.ok(bones.leftUpperArm.rotation.z > 1)
      assert.ok(bones.rightUpperArm.rotation.z < -1)
      assert.ok(bones.spine.rotation.x < 0)
    }
  }
  assert.ok(bones.leftUpperArm.rotation.z < -1)
  assert.ok(bones.rightUpperArm.rotation.z > 1)
})

test('new reply gestures move distinct joints and return to rest', () => {
  const poses = {
    bow: b => b.spine.rotation.x > .3,
    welcome: b => Math.abs(b.leftUpperArm.rotation.z) < .15 && Math.abs(b.rightUpperArm.rotation.z) < .15,
    lookup: b => b.neck.rotation.x < -.18,
    breathe: b => b.spine.rotation.x < -.03 && b.leftUpperArm.rotation.z > -1.05,
  }
  for (const [name, check] of Object.entries(poses)) {
    const { motion, bones } = rig(true)
    motion.setCue('listen', name)
    for (let i = 0; i < 40; i++) motion.update(1/30)
    assert.ok(check(bones), name)
    for (let i = 0; i < 110; i++) motion.update(1/30)
    assert.ok(!check(bones), name)
  }
})
