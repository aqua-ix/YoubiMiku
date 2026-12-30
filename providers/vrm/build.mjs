import { createHash } from 'node:crypto'
import { mkdirSync } from 'node:fs'
import { build } from 'esbuild'
import { readFileSync, writeFileSync } from 'node:fs'

const { metafile, outputFiles } = await build({
  entryPoints: ['viewer.js'], outfile: 'build/viewer.js',
  write: false, bundle: true, minify: true, target: 'chrome80', legalComments: 'eof', metafile: true,
})
const modules = new Set()
for (const [path, { bytesInOutput }] of Object.entries(metafile.outputs['build/viewer.js'].inputs)) {
  const root = path.match(/^node_modules\/(?:@[^/]+\/)?[^/]+/)?.[0]
  if (root && bytesInOutput) modules.add(root)
}
const notices = [...modules].sort().map(root => {
  const { name, version, license } = JSON.parse(readFileSync(root + '/package.json', 'utf8'))
  if (!license) throw Error('Missing license for ' + name)
  return { module: name + ' ' + version, title: license, text: readFileSync(root + '/LICENSE', 'utf8') }
})
const site = process.argv[2] || 'build/site'
const licenses = process.argv[2] || 'build/notices'
mkdirSync(licenses, { recursive: true })
writeFileSync(licenses + '/viewer-licenses.json', JSON.stringify(notices))
mkdirSync(site, { recursive: true })
const source = outputFiles[0].text
const hash = createHash('sha256').update(source).digest('base64')
const html = readFileSync('index.html', 'utf8')
  .replace('VIEWER_HASH', hash).replace('VIEWER_SOURCE', () => source)
writeFileSync(site + '/index.html', html)
