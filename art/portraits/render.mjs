// Run node art/portraits/render.mjs with Inkscape and ImageMagick.
import { readFileSync, writeFileSync, mkdirSync, mkdtempSync, rmSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { tmpdir } from 'node:os'
import { fileURLToPath } from 'node:url'

process.chdir(fileURLToPath(new URL('.',import.meta.url)))
const out = '../../apps/android/src/product/res/drawable-nodpi'
const temp = mkdtempSync(tmpdir() + '/portraits-')
mkdirSync(out,{recursive:true})
const source = readFileSync('miku.svg','utf8')
const between = (a,b) => {
    const start = source.indexOf(a)
    const end = source.indexOf(b,start+1)
    if (start < 0 || end < 0) throw Error(a)
    return source.slice(start,end)
}
const header = source.slice(0,source.indexOf('</defs>')+7)
const svg = content => header + content + '</svg>'
const face = between('<path fill="#ffe8df"', '<use ')
const eyes = between('<use ', '<path d="M-7 54')
const mic = between('<path d="M-58 31', '<path fill="url(#bang)')
const frame = content => '<g transform="translate(0 95)">'+content+'</g>'
const mirror = content => content+'<g transform="scale(-1 1)">'+content+'</g>'
const path = (fill,d,stroke='none',width=1) =>
    `<path fill="${fill}" d="${d}" stroke="${stroke}" stroke-width="${width}"/>`
const smile = between('<path d="M-7 54','<path d="M-58 31')
const mouth = (d,color='none') => path(color,d,'#a84e63',1.5)
const closed = mirror(path('none','M15 29Q27 37 43 28','#422f41',2.6))
const blush = mirror('<ellipse cx="35" cy="46" rx="11" ry="4" fill="#ffb0af" opacity=".6"/>')
const gaze = transform => '<g transform="'+transform+'">'+eyes+'</g>'
const expressions = {
    idle: eyes+smile,
    blink: closed+blush+smile,
    delight: mirror(path('none','M15 32Q26 11 43 31','#412c40',3))+blush+mouth('M-10 52Q0 54 10 52Q1 71 -10 52Z','#ff9296'),
    shy: gaze('translate(0 9) scale(1 .83)')+blush+mouth('M-5 56Q0 53 5 56'),
    curious: gaze('translate(0 -3) scale(1 1.06)')+mouth('M-4 55a4 5 0 1 0 8 0a4 5 0 1 0 -8 0','#ffaaa4'),
    thinking: gaze('translate(-4 -2)')+mouth('M-6 55Q-2 52 5 55'),
    listen: gaze('translate(0 -2)')+mouth('M-7 52Q0 54 7 52Q0 65 -7 52Z','#ff979e'),
    nod: closed+blush+mouth('M-8 53Q0 61 8 53'),
    concern: gaze('translate(0 6) scale(1 .9)')+mouth('M-7 57Q0 50 7 57')+
        mirror(path('none','M16 0Q25 9 39 7','#856376',1.6))
}
const gold = (d,fill='#ffda55') => path(fill,d,'#bc7536',1.1)
const ribbon = mirror(path('#fffefa','M0 -54Q26 -97 68 -91Q64 -50 9 -44Z','#8894a4',1.3)+
    path('#dce7f6','M5 -51Q46 -59 60 -84Q40 -67 20 -66Z'))
const pony = gold('M20 -41Q98 -101 97 -13L85 -28Q99 -3 83 15Q78 -26 43 -15Z','#ffb531')
const rinHair = gold('M-70 20Q-90 -54 -22 -56Q79 -79 72 22L87 66L55 49L62 68L32 53H-32L-61 70L-54 53L-83 66Z','#ffbe3f')
const lenHair = gold('M-59 64L-78 72L-67 40L-86 50L-71 13L-84 20Q-75 -65 -9 -59Q67 -83 80 10L71 8L86 51L66 38L79 68L44 53Z','#ffb936')
const phones = mirror(path('#fffaf6','M54 0Q77 -5 77 26Q76 55 52 49Z','#525164',2)+
    path('#ffb82f','M66 10Q78 28 64 42L61 39Q70 25 61 13Z'))
const rinBangs = gold('M-56 63Q-82 23 -60 -22C-42 -76 52 -74 67 -6Q78 37 55 60Q57 15 34 -17Q30 4 4 15L15 -6Q-5 16 -26 16Q-9 1 -8 -13Q-26 5 -49 8Z')+
    path('#fff4ac','M-51 -18Q-23 -51 25 -44L9 -37L1 -41Q-28 -37 -51 -18Z')+
    path('none','M-56 -5L-31 -20M-51 2L-26 -13','white',4)
const lenBangs = gold('M-53 51L-69 2L-83 8L-59 -33L-73 -31Q-49 -60 -21 -55Q-28 -77 -53 -84Q-21 -89 -3 -70Q17 -99 53 -88Q27 -83 15 -61Q55 -64 81 -22L66 -28L79 14L61 3L54 55L42 -13L26 4L29 -15L8 20L-14 -14L-30 5L-33 -18L-52 6Z')+
    path('#fff3a2','M-50 -29L-23 -47L-26 -40L-4 -49L19 -36L9 -38L13 -24L-9 -36L-27 -30L-23 -35Z')
const shorts = path('#363749','M-32 230H32L40 281L5 284L0 264L-5 284L-40 281Z','#343447')+
    mirror(path('#ffb523','M4 279L39 276L40 281L5 284Z'))
const collar = path('#373a54','M-24 165L-19 193L0 177L19 193L24 165Z','#343447')
const bow = mirror(path('#ffb820','M0 187L23 177L20 201L6 196L18 221L2 215Z','#ce8034'))
const tie = between('<path fill="#25c2d0"', '<path d="M-8 223').replace('#25c2d0','#ffbb20')
const clothes = content => '<g stroke="#343447" stroke-width="1.2">'+content+'</g>'
const legs = between('<g id="leg-left"', '<g id="arm-left"')
const arm = between('<g id="arm-right"', '<g id="torso"')
const top = between('<path fill="#bbc1cb"', '<path fill="#98aaba"').replace('#bbc1cb','#fffef9').replace('#8592a4','#d7e3ee')
const goldTrim = s => s.replaceAll(/#(?:50dada|28c9d2|59dddd)/g,'#ffc338')
function render(name,content) {
    const input = temp+'/'+name+'.svg'
    writeFileSync(input,svg(content).replace('-170 0 340 400','-167 0 334 400'))
    execFileSync('inkscape',[input,'-w','750','-h','900','-o',input+'.png'],{stdio:'ignore'})
    execFileSync('convert',[input+'.png','-define','webp:lossless=true',out+'/'+name+'.webp'])
}
const iconOnly = process.argv[2] === '--icon'
if (!iconOnly) for(const [name,content] of Object.entries(expressions)) render('face_'+name,frame(content))
for(const id of ['miku','rin','len']) {
    const miku = id==='miku', rin = id==='rin'
    const tails = miku ? between('<g id="tail-left"', '<g stroke="#343447"') : ''
    const body = clothes(miku ? legs+between('<g id="torso">','</g></g>')+'</g>' :
        goldTrim(legs)+shorts+top+collar+(rin ? bow : tie))
    const sleeve = clothes(miku ? arm : goldTrim(arm))
    const head = frame((miku ? between('<path fill="#2497af"', '<path fill="#ffe8df"') :
        (rin ? ribbon+rinHair : pony+lenHair)+phones)+face)
    const fringe = frame(mic+(miku ? between('<path fill="url(#bang)', '</g></svg>') : rin ? rinBangs : lenBangs))
    if (miku) {
        if (!iconOnly) render('tails',tails)
        // Shorten the twin tails to fit the round launcher and in-app badges.
        const iconTails = '<g transform="translate(0 25) scale(.78 .45)">'+
            tails+'</g>'
        const icon = temp+'/launcher.svg'
        const background = '<rect x="-128" y="-26" width="256" height="256" fill="#ccfff5"/>'
        writeFileSync(icon,svg(background+iconTails+head+frame(expressions.idle)+fringe)
            .replace('width="340" height="400" viewBox="-170 0 340 400"',
                     'width="512" height="512" viewBox="-128 -26 256 256"'))
        execFileSync('inkscape',[icon,'-o',icon+'.png'],{stdio:'ignore'})
        execFileSync('convert',[icon+'.png','-strip','PNG24:'+out+'/launcher_face.png'])
    }
    if (iconOnly) break
    if (id!=='len') render(miku?'sleeve_aqua':'sleeve_gold',sleeve)
    render('avatar_'+id,body)
    render('head_'+id,head)
    render('fringe_'+id,fringe)
    if (process.argv[2]) {
        const folder = process.argv[2]
        for (const [name,expression] of Object.entries(expressions)) {
            writeFileSync(folder+'/'+id+'_'+name+'.svg',svg(tails+mirror(sleeve)+body+head+frame(expression)+fringe))
        }
    }
}
rmSync(temp,{recursive:true})
