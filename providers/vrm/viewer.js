import { createMotion } from './motion.js'
import * as THREE from 'three'
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js'
import { VRMLoaderPlugin, VRMUtils } from '@pixiv/three-vrm'

let failure = 'model'
async function display(buffer, simple, offset) {
  const manager = new THREE.LoadingManager()
  manager.setURLModifier(url => {
    if (!url.startsWith('blob:') && !url.startsWith('data:')) throw Error('External resource')
    return url
  })
  document.title = 'parsing'
  const loader = new GLTFLoader(manager)
  loader.register(parser => new VRMLoaderPlugin(parser))
  if (simple) loader.register(parser => {
    parser.textureLoader = new THREE.TextureLoader(manager)
    return { name: 'local_texture_compat' }
  })
  const gltf = await loader.parseAsync(buffer, '')
  const vrm = gltf.userData.vrm
  if (!vrm) throw Error('VRM required')
  VRMUtils.rotateVRM0(vrm)
  if (simple) {
    // Avoid device-specific MToon shader failures while retaining the rig and textures.
    const basic = material => new THREE.MeshBasicMaterial({
      map: material.map ?? null, color: material.color ?? 0xffffff,
      transparent: material.transparent, opacity: material.opacity,
      alphaTest: material.alphaTest, side: material.isOutline ? THREE.FrontSide : material.side,
      visible: !material.isOutline,
    })
    vrm.scene.traverse(mesh => {
      if (!mesh.isMesh) return
      mesh.material = Array.isArray(mesh.material) ? mesh.material.map(basic) : basic(mesh.material)
      mesh.frustumCulled = false
    })
  }
  const scene = new THREE.Scene()
  const key = new THREE.DirectionalLight(0xfff5ea, 2)
  key.position.set(1, 2, 3)
  scene.add(vrm.scene, key, new THREE.HemisphereLight(0xffffff, 0xb8cdff, 1.8))
  const bone = name => vrm.humanoid.getNormalizedBoneNode(name)
  bone('leftUpperArm').rotation.z = -1.18
  bone('rightUpperArm').rotation.z = 1.18
  vrm.update(0)
  scene.updateMatrixWorld(true)
  const head = bone('head').getWorldPosition(new THREE.Vector3())
  const hips = bone('hips').getWorldPosition(new THREE.Vector3())
  const scale = head.y - hips.y
  // Sample the resting eye line once so gestures never move the camera.
  const eyes = ['leftEye', 'rightEye'].map(bone).filter(Boolean)
  const eyeY = eyes.length
    ? eyes.reduce((sum, eye) => sum + eye.getWorldPosition(new THREE.Vector3()).y, 0) / eyes.length
    : head.y + .098 * scale
  const camera = new THREE.PerspectiveCamera(25, 1, .01, 100)
  document.title = failure = 'graphics-init'
  const canvas = document.createElement('canvas')
  const context = canvas.getContext('webgl2', { alpha: true, antialias: !simple }) ||
    canvas.getContext('webgl2', { alpha: true, antialias: false })
  if (!context) throw Error('WebGL 2 unavailable')
  const renderer = new THREE.WebGLRenderer({ canvas, context, alpha: true })
  renderer.setPixelRatio(simple ? 1 : Math.min(devicePixelRatio, 1.5))
  let shaderFailed = false
  renderer.debug.onShaderError = () => { shaderFailed = true }
  canvas.addEventListener('webglcontextlost', () => { document.title = 'context-lost' })
  failure = 'failed'
  document.body.append(renderer.domElement)
  let close = false
  const reduced = matchMedia('(prefers-reduced-motion: reduce)')
  const motion = createMotion(vrm, close)
  // Compose owns the foreground. Test the selected point against the current pose.
  const ray = new THREE.Raycaster()
  // Use the skinning bones of the hit triangle so a moving arm remains an arm.
  const regions = new Map()
  for (const [part, names] of Object.entries({
    HEAD: ['head'], SHOULDER: ['shoulder'], ARM: ['upperArm', 'lowerArm'],
    HAND: ['hand'], LEG: ['upperLeg', 'lowerLeg'], FOOT: ['foot', 'toes'],
    BODY: ['neck', 'upperChest', 'chest', 'spine', 'hips'],
  })) {
    for (const name of names) {
      const suffix = name[0].toUpperCase() + name.slice(1)
      for (const key of [name, 'left' + suffix, 'right' + suffix]) {
        const node = vrm.humanoid.getRawBoneNode(key)
        if (node) regions.set(node, part)
      }
    }
  }
  function skinRegion({ object, face }) {
    const { skinIndex, skinWeight } = object.geometry.attributes
    if (!object.skeleton || !skinIndex || !skinWeight || !face) return null
    const weights = new Map()
    for (const vertex of [face.a, face.b, face.c]) {
      for (let i = 0; i < 4; i++) {
        const weight = skinWeight.getComponent(vertex, i)
        if (!weight) continue
        let node = object.skeleton.bones[skinIndex.getComponent(vertex, i)]
        while (node && !regions.has(node)) node = node.parent
        const part = regions.get(node)
        if (part) weights.set(part, (weights.get(part) || 0) + weight)
      }
    }
    return [...weights].sort((a,b) => b[1] - a[1])[0]?.[0]
  }
  window.avatarPart = (x, y) => {
    if (!(x >= 0 && x <= 1 && y >= 0 && y <= 1)) return null
    ray.setFromCamera(new THREE.Vector2(2 * x - 1, 1 - 2 * y), camera)
    const hit = ray.intersectObject(vrm.scene, true).find(h => h.object.visible && h.object.isMesh)
    if (!hit) return null
    const region = skinRegion(hit)
    if (region && region !== 'HEAD' && region !== 'BODY') return region
    const position = name => bone(name).getWorldPosition(new THREE.Vector3())
    const relative = hit.point.clone().sub(position('head')).divideScalar(scale)
    if (region === 'HEAD' || relative.y > -.06) {
      if (relative.y > .17) return 'HEAD'
      return relative.y > -.06 && Math.abs(relative.x) < .2 ? 'FACE' : 'HAIR'
    }
    if (relative.y > -.25 && Math.abs(relative.x) > .2) return 'SHOULDER'
    if (relative.y > -.56) return 'CHEST'
    if (relative.y > -.91) return 'BELLY'
    return 'BODY'
  }
  let last = 0
  function frame(now) {
    if (document.hidden || reduced.matches) return
    scheduled = requestAnimationFrame(frame)
    if (now - last < 1000 / 30 - .7) return
    motion.update(Math.min(.08, (now - last) / 1000))
    last = now
    renderer.render(scene, camera)
  }
  let verified = false
  function verify() {
    if (shaderFailed || context.isContextLost()) return false
    const w = context.drawingBufferWidth, h = context.drawingBufferHeight
    const row = new Uint8Array(w * 4)
    for (const ratio of [.5, .62, .4, .7, .3]) {
      context.readPixels(0, Math.floor(h * ratio), w, 1, context.RGBA, context.UNSIGNED_BYTE, row)
      let visible = 0
      for (let i = 3; i < row.length; i += 4) if (row[i] > 20) visible++
      if (visible > w * .02) return true
    }
    return false
  }
  function draw() {
    if (!innerHeight || !innerWidth) return
    camera.aspect = innerWidth / innerHeight
    const height = Math.max(close ? .72 : 1.68,
      (close ? .67 : .83) / camera.aspect) * scale
    const targetY = offset > 0 && !close ? eyeY - scale * .278 : head.y + scale * (close ? .18 : -.18)
    camera.position.set(head.x, targetY + height * offset, head.z + height / (2 * Math.tan(Math.PI * 25 / 360)))
    camera.updateProjectionMatrix()
    renderer.setSize(innerWidth, innerHeight, false)
    renderer.render(scene, camera)
    if (!verified && innerWidth >= 8 && innerHeight >= 8) {
      verified = verify()
      document.title = verified ? 'ready' : shaderFailed ? 'shader' : 'blank'
    }
  }
  window.avatarOffset = (value, portrait) => {
    if (offset === value && close === portrait) return
    close = portrait
    motion.setCompact(close)
    offset = value
    draw()
  }
  addEventListener('resize', draw)
  renderer.domElement.addEventListener('webglcontextrestored', draw)
  let scheduled
  function resume() {
    cancelAnimationFrame(scheduled)
    last = performance.now()
    scheduled = requestAnimationFrame(frame)
  }
  window.companionCue = (cue, gesture) => motion.setCue(cue, gesture)
  document.addEventListener('visibilitychange', resume)
  reduced.addEventListener?.('change', resume)
  document.title = 'drawing'
  draw()
  resume()
}

async function loadModel(simple, offset) {
  document.title = 'loading'
  const response = await fetch('/models/current.vrm', { cache: 'no-store', mode: 'same-origin' })
  if (!response.ok) throw Error('Model unavailable')
  const buffer = await response.arrayBuffer()
  const header = new DataView(buffer)
  if (buffer.byteLength < 20 || buffer.byteLength > 96 * 1024 * 1024 ||
      header.getUint32(0, true) !== 0x46546c67 || header.getUint32(4, true) !== 2 ||
      header.getUint32(8, true) !== buffer.byteLength) throw Error('Invalid GLB')
  await display(buffer, simple, offset)
}

window.loadModel = (simple, offset = 0) => {
  delete window.loadModel
  loadModel(simple, offset).catch(error => {
    console.error(error)
    document.title = failure === 'graphics-init' ? 'graphics' : failure
  })
  return true
}
document.title = 'viewer'
